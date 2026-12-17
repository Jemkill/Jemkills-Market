package com.catapult.cucharon.importar

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.catapult.cucharon.datos.Ajustes
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categorias
import com.catapult.cucharon.datos.Modo
import com.catapult.cucharon.datos.MotorVoz
import com.catapult.cucharon.datos.Receta
import com.catapult.cucharon.extraer.Categorizador
import com.catapult.cucharon.extraer.Extraida
import com.catapult.cucharon.extraer.Extractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.util.Date
import java.util.UUID

/** Cómo va la importación, para la pantalla. */
data class EstadoImportacion(
    val activa: Boolean = false,
    /** Qué se está importando ahora (el enlace o el nombre del archivo). */
    val actual: String = "",
    val etapa: String = "",
    /** 0..1, o null si no se sabe cuánto falta. */
    val progreso: Float? = null,
    val registro: List<String> = emptyList(),
    /** Lo que espera su turno (se puede compartir un vídeo tras otro). */
    val enCola: List<String> = emptyList(),
    /** Recetas ya importadas en esta tanda: (id, título). */
    val terminadas: List<Pair<String, String>> = emptyList(),
    val fallidas: List<String> = emptyList(),
    /** Si la tanda era de una sola receta, su id: la pantalla salta a ella. */
    val recetaId: String? = null,
    val error: String? = null,
)

/**
 * Junta todas las fuentes gratis de un vídeo y saca la receta:
 * 1. web de la receta (si el enlace es una web o el vídeo la enlaza) → exacta;
 * 2. descripción y capítulos; 3. comentarios fijados o del autor;
 * 4. texto en pantalla (OCR); 5. subtítulos; 6. audio transcrito.
 * Las dos últimas fuentes lentas se usan según Ajustes (por defecto, solo si falta la receta).
 */
object Importador {

    private const val TAG = "Importador"
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    private class Pendiente(val nombre: String, val bloque: suspend () -> Receta)
    private val cola = ArrayDeque<Pendiente>()

    private val _estado = MutableStateFlow(EstadoImportacion())
    val estado: StateFlow<EstadoImportacion> = _estado.asStateFlow()

    private val plataformasVideo = listOf(
        "tiktok.", "youtube.", "youtu.be", "instagram.", "facebook.", "fb.watch", "x.com", "twitter.",
        "pinterest.", "pin.it", "vimeo.", "dailymotion.", "twitch.", "threads.", "snapchat.", "kwai", "likee",
        "bilibili.", "reddit.", "redd.it", "tumblr.",
    )

    private val enlace = Regex("https?://[^\\s<>\"']+")

    /** El primer enlace de un texto compartido («Mira este vídeo https://vm.tiktok.com/…»). */
    fun enlaceDe(texto: String): String? = enlace.find(texto)?.value?.trimEnd('.', ',', ')', '!')

    /** Todos los enlaces de un texto, sin repetir y en orden. */
    fun enlacesDe(texto: String): List<String> =
        enlace.findAll(texto).map { it.value.trimEnd('.', ',', ')', '!') }.distinct().toList()

    /**
     * Si el texto es sobre todo una lista de enlaces (varios vídeos pegados o compartidos de golpe), esos
     * enlaces; si no (una receta con algún enlace dentro), lista vacía.
     */
    fun listaDeEnlaces(texto: String): List<String> {
        val todos = enlacesDe(texto)
        if (todos.size < 2) return emptyList()
        val resto = enlace.replace(texto, " ").trim()
        return if (resto.length < 120 * todos.size) todos else emptyList()
    }

    private val numeroTikTok = Regex("tiktok\\.com/.*?/(?:video|photo)/(\\d+)")

    /** Lo que identifica un vídeo para no repetirlo: el número en TikTok; si no, el enlace sin adornos. */
    fun claveVideo(url: String): String =
        numeroTikTok.find(url)?.groupValues?.get(1)?.let { "tiktok:$it" }
            ?: url.trim().substringBefore('#').substringBefore("?utm").trimEnd('/')

    /** Claves de lo que ya está en el recetario. */
    fun clavesImportadas(): Set<String> = Almacen.recetas.value.filter { it.url.isNotBlank() }.map { claveVideo(it.url) }.toSet()

    /** Claves de lo que se está importando ahora o espera en la cola. */
    fun clavesEnCola(): Set<String> = _estado.value.let { e ->
        (if (e.activa) listOf(e.actual) else emptyList()) + e.enCola
    }.map { claveVideo(it) }.toSet()

    /**
     * Varios enlaces a la cola: se importan uno tras otro, también con el móvil bloqueado. Se saltan los que
     * ya están en el recetario o en la cola. Devuelve cuántos se han añadido.
     */
    fun importarVarios(contexto: Context, urls: List<String>): Int {
        val saltar = clavesImportadas() + clavesEnCola()
        val nuevos = urls.distinctBy { claveVideo(it) }.filter { claveVideo(it) !in saltar }
        nuevos.forEach { importarEnlace(contexto, it) }
        return nuevos.size
    }

    fun limpiar() {
        if (!_estado.value.activa) _estado.value = EstadoImportacion()
    }

    /** Cancela la actual y vacía la cola. */
    @Synchronized
    fun cancelar() {
        cola.clear()
        trabajo?.cancel()
        _estado.update { it.copy(activa = false, etapa = "Cancelado", progreso = null, enCola = emptyList()) }
    }

    /** Una receta copiada de cualquier sitio (WhatsApp, una web, una nota...). */
    fun importarTexto(texto: String) = empezar("Texto pegado") {
        etapa("Leyendo el texto…")
        val conIa = if (IA.hayAlguna()) {
            etapa("La IA está leyendo la receta…")
            IA.recetaDeTexto(Gemini.Contexto(textoExtra = texto), { apuntar(it) })
        } else null
        val traducido = if (conIa != null) texto else Traductor.alEspanol(texto) { apuntar(it) }
        val e = conIa ?: Extractor.deTextoEscrito(traducido)
        apuntar(resumen("Texto", e, texto.isBlank()))
        val titulo = e.titulo.ifBlank { Extractor.limpiarTitulo(traducido.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()) }
        Receta(
            id = UUID.randomUUID().toString(), titulo = titulo, plataforma = "Texto",
            raciones = e.raciones, tiempo = e.tiempo, ingredientes = e.ingredientes, pasos = e.pasos, notas = e.notas,
            textoDescripcion = texto, categorias = categoriasPara(null, titulo, e.ingredientes),
        )
    }

    /**
     * @param todo usa también audio y texto en pantalla aunque ya haya receta («Sacar todo»).
     * @param existente al volver a sacar una receta guardada: conserva su id, fecha y favorita.
     */
    fun importarEnlace(contexto: Context, url: String, todo: Boolean = false, existente: Receta? = null) =
        empezar(url.trim()) { importarEnlaceInterno(contexto.applicationContext, url.trim(), todo, existente) }

    fun importarArchivo(contexto: Context, uri: Uri, tipo: String?) {
        val ctx = contexto.applicationContext
        // Se copia ya (fuera del hilo principal): el permiso para leer lo compartido puede caducar
        // mientras espera en la cola.
        ambito.launch {
            val copia = runCatching { copiarAlMovil(ctx, uri) }.getOrNull()
            if (copia == null) {
                _estado.update { it.copy(error = "No se pudo abrir el archivo compartido.") }
                return@launch
            }
            empezar(copia.second ?: "Archivo del móvil") {
                try {
                    importarArchivoInterno(ctx, Uri.fromFile(copia.first), tipo.orEmpty(), copia.second)
                } finally {
                    copia.first.delete()
                }
            }
        }
    }

    @Synchronized
    private fun empezar(nombre: String, bloque: suspend () -> Receta) {
        if (_estado.value.activa) {
            cola.addLast(Pendiente(nombre, bloque))
            _estado.update { it.copy(enCola = cola.map { p -> p.nombre }) }
            return
        }
        // Tanda nueva si no queda nada a medias de la anterior.
        val previo = _estado.value
        _estado.value = EstadoImportacion(
            activa = true, actual = nombre, etapa = "Empezando…",
            terminadas = if (previo.recetaId == null) previo.terminadas else emptyList(),
            fallidas = if (previo.recetaId == null) previo.fallidas else emptyList(),
        )
        lanzar(nombre, bloque)
    }

    private fun lanzar(nombre: String, bloque: suspend () -> Receta) {
        trabajo = ambito.launch {
            try {
                val receta = bloque()
                Almacen.guardar(receta)
                _estado.update { it.copy(terminadas = it.terminadas + (receta.id to receta.titulo)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Fallo al importar", e)
                apuntar("✖ ${e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: e.javaClass.simpleName}")
                _estado.update { it.copy(error = mensajeError(e), fallidas = it.fallidas + nombre) }
            }
            siguiente()
        }
    }

    @Synchronized
    private fun siguiente() {
        val p = cola.removeFirstOrNull()
        if (p == null) {
            _estado.update {
                val una = it.terminadas.size == 1 && it.fallidas.isEmpty()
                it.copy(activa = false, etapa = "Hecho", progreso = null, enCola = emptyList(),
                    recetaId = if (una) it.terminadas[0].first else null)
            }
            return
        }
        _estado.update {
            it.copy(actual = p.nombre, etapa = "Empezando…", progreso = null, registro = emptyList(), error = null,
                enCola = cola.map { q -> q.nombre })
        }
        lanzar(p.nombre, p.bloque)
    }

    /** Copia un archivo compartido a la caché; devuelve el archivo y su nombre original. */
    private fun copiarAlMovil(ctx: Context, uri: Uri): Pair<File, String?> {
        val nombre = nombreArchivo(ctx, uri)
        val ext = nombre?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 } ?: "bin"
        val destino = File(ctx.cacheDir, "compartidos/${UUID.randomUUID()}.$ext").apply { parentFile?.mkdirs() }
        ctx.contentResolver.openInputStream(uri)?.use { e -> destino.outputStream().use { e.copyTo(it) } }
            ?: error("No se pudo abrir")
        return destino to nombre
    }

    private fun mensajeError(e: Throwable): String {
        val m = (e.message ?: "").lowercase()
        return when {
            "unsupported url" in m -> "Ese enlace no es de un vídeo que se pueda leer."
            "private" in m || "login" in m || "cookies" in m -> "El vídeo es privado o la web pide iniciar sesión."
            "unable to resolve host" in m || "network" in m || "timed out" in m -> "Sin conexión o la web no responde."
            else -> "No se pudo leer el vídeo. Si pasa con muchos, prueba Ajustes › «Actualizar el lector de vídeos»."
        }
    }

    // ------------------------------------------------------------------ enlaces

    private suspend fun importarEnlaceInterno(ctx: Context, url: String, todo: Boolean, existente: Receta?): Receta {
        val prefs = Ajustes.valor.value
        val carpeta = carpetaTemporal(ctx)
        try {
            val esVideo = plataformasVideo.any { url.lowercase().contains(it) }

            // Una web de recetas pegada directamente.
            if (!esVideo) {
                etapa("Buscando la receta en la web…")
                WebReceta.buscar(url)?.let { web ->
                    apuntar("✔ Receta encontrada en la web")
                    val receta = traducirExtraida(web.receta)
                    return crearReceta(
                        ctx, existente, Extractor.combinar(receta.titulo, listOf(receta)),
                        url = url, autor = web.autor, plataforma = "Web", miniatura = web.imagen, webReceta = url,
                    )
                }
                apuntar("La página no trae la receta en formato estándar; se prueba como vídeo")
            }

            etapa("Leyendo el vídeo…")
            val info = Video.leerInfo(url, File(carpeta, "info"), prefs.subtitulos)
            apuntar("✔ ${info.plataforma}: «${info.titulo.take(60)}»")

            // Descripción (y capítulos de YouTube).
            val descripcionOriginal = buildString {
                append(info.descripcion)
                if (info.capitulos.isNotEmpty()) append("\n\nCapítulos:\n" + info.capitulos.joinToString("\n"))
            }.trim()

            // Comentarios fijados o del autor.
            var comentarios = emptyList<String>()
            if (prefs.comentarios) {
                etapa("Buscando la receta en los comentarios del autor…")
                comentarios = runCatching { Video.leerComentarios(url, File(carpeta, "comentarios")) }
                    .onFailure { Log.w(TAG, "comentarios", it) }.getOrDefault(emptyList())
                if (comentarios.isEmpty()) apuntar("· Sin comentarios fijados ni del autor")
            }
            val comentariosOriginal = comentarios.joinToString("\n\n")

            // Web de la receta enlazada en la descripción o en los comentarios del autor.
            var web: WebReceta.Encontrada? = null
            if (prefs.web) {
                val enlaces = (WebReceta.enlaces(descripcionOriginal) + WebReceta.enlaces(comentariosOriginal)).distinct()
                if (enlaces.isNotEmpty()) {
                    etapa("Mirando los enlaces del autor…")
                    for (e in enlaces) {
                        web = runCatching { WebReceta.buscar(e) }.getOrNull()
                        if (web != null) break
                    }
                    apuntar(if (web != null) "✔ Receta exacta en ${web.url}" else "· Los enlaces no llevan a una receta")
                }
            }
            val deWeb = web?.let { traducirExtraida(it.receta) }
            val subs = info.subtitulo
            val subsOriginal = subs?.lineas?.joinToString("\n").orEmpty()

            // Con IA (si hay alguna clave): Gemini viendo el vídeo o, si no, las demás leyendo sus textos.
            if (IA.hayAlguna() && deWeb?.completa != true) {
                val contexto = Gemini.Contexto(
                    titulo = info.titulo, autor = info.autor, descripcion = descripcionOriginal,
                    comentarios = comentariosOriginal, subtitulos = subsOriginal,
                )
                val r = conIA(ctx, url, carpeta, info.duracion, contexto)
                if (r != null) {
                    val portadaIA = File(carpeta, "portada.jpg").takeIf { descargarImagen(info.miniatura, it) }
                    return crearReceta(
                        ctx, existente, r.receta.copy(titulo = r.receta.titulo.ifBlank { Extractor.limpiarTitulo(info.titulo) }),
                        url = info.urlWeb, autor = info.autor, plataforma = info.plataforma,
                        miniatura = info.miniatura, fotoLocal = portadaIA,
                        textoDescripcion = descripcionOriginal, textoSubtitulos = subsOriginal, textoAudio = r.transcripcion,
                        textoComentarios = comentariosOriginal, webReceta = web?.url.orEmpty(),
                    )
                }
                apuntar("· Ninguna IA ha podido; se usa el método sin IA")
            }

            // Sin IA: se traduce todo al español y se saca con reglas.
            val textoDescripcion = Traductor.alEspanol(descripcionOriginal) { apuntar(it) }
            val desc = Extractor.deTextoEscrito(textoDescripcion)
            apuntar(resumen("Descripción", desc, textoDescripcion.isBlank()))
            var textoComentarios = ""
            var coment = Extraida()
            if (comentarios.isNotEmpty()) {
                textoComentarios = Traductor.alEspanol(comentariosOriginal) { apuntar(it) }
                coment = Extractor.deTextoEscrito(textoComentarios)
                apuntar(resumen("Comentarios del autor", coment, false))
            }

            // Subtítulos (se traducen si no hay en español).
            val lineasSubs = subs?.lineas?.let { Traductor.alEspanolLineas(it) { m -> apuntar(m) } }.orEmpty()
            val textoSubtitulos = lineasSubs.joinToString("\n")
            val deSubs = when {
                subs == null -> Extraida()
                subs.automatico || Subtitulos.pareceHabla(lineasSubs) -> Extractor.deHabla(lineasSubs)
                else -> Extractor.deTextoEscrito(textoSubtitulos)
            }
            if (prefs.subtitulos) {
                apuntar(if (subs == null) "· Sin subtítulos" else resumen("Subtítulos (${subs.idioma}${if (subs.automatico) ", automáticos" else ""})", deSubs, false))
            }

            // Portada: muchas llevan el nombre del plato o hasta los ingredientes escritos.
            val portada = File(carpeta, "portada.jpg").takeIf { descargarImagen(info.miniatura, it) }
            var textoPortada = ""
            if (portada != null && prefs.pantalla != Modo.NUNCA) {
                textoPortada = runCatching { Pantalla.leerImagen(ctx, Uri.fromFile(portada)).joinToString("\n") }.getOrDefault("")
            }

            val hastaAhora = Extractor.combinar(info.titulo, listOfNotNull(deWeb, desc, coment, deSubs))
            val falta = !hastaAhora.completa
            val quiereAudio = prefs.audio == Modo.SIEMPRE || (prefs.audio == Modo.AUTO && falta) || (todo && prefs.audio != Modo.NUNCA)
            val quierePantalla = prefs.pantalla == Modo.SIEMPRE || (prefs.pantalla == Modo.AUTO && falta) || (todo && prefs.pantalla != Modo.NUNCA)
            if (!falta && !todo) apuntar("✔ Receta completa sin necesidad de audio ni texto en pantalla")

            val lentas = fuentesLentas(ctx, url, carpeta, quiereAudio, quierePantalla, duracionS = info.duracion)
            val textoPantalla = listOf(textoPortada, lentas.textoPantalla).filter { it.isNotBlank() }.joinToString("\n")
            val dePantalla = if (textoPantalla.isBlank()) null else Extractor.deTextoEscrito(textoPantalla)

            var partes = listOfNotNull(deWeb, desc, coment, dePantalla, deSubs, lentas.deAudio)
            var final = Extractor.combinar(info.titulo, partes)
            var webFinal = web?.url.orEmpty()

            // Último recurso: la misma receta publicada en alguna web (buscada por el título).
            if (prefs.buscarInternet && final.ingredientes.size < 2 && final.pasos.size < 2) {
                etapa("Buscando esta receta en internet…")
                val parecida = runCatching { BuscadorWeb.buscar(final.titulo, cuantas = 4) }.getOrDefault(emptyList())
                    .firstOrNull { BuscadorWeb.mismoPlato(final.titulo, it.receta.titulo) }
                if (parecida != null) {
                    apuntar("✔ Receta parecida en ${parecida.url} (revísala: no sale del vídeo)")
                    val r = traducirExtraida(parecida.receta)
                    partes = listOf(r.copy(titulo = final.titulo, notas = listOf(
                        "En el vídeo no venía la receta; esta es una parecida sacada de ${parecida.url}.", r.notas,
                    ).filter { it.isNotBlank() }.joinToString("\n"))) + partes
                    final = Extractor.combinar(info.titulo, partes)
                    webFinal = parecida.url
                } else {
                    apuntar("· No se ha encontrado en internet")
                }
            }

            return crearReceta(
                ctx, existente, final,
                url = info.urlWeb, autor = info.autor.ifBlank { web?.autor.orEmpty() }, plataforma = info.plataforma,
                miniatura = info.miniatura.ifBlank { web?.imagen.orEmpty() }, fotoLocal = portada,
                textoDescripcion = textoDescripcion, textoSubtitulos = textoSubtitulos, textoAudio = lentas.textoAudio,
                textoComentarios = textoComentarios, textoPantalla = textoPantalla, webReceta = webFinal,
            )
        } finally {
            carpeta.deleteRecursively()
        }
    }

    private class ResultadoIA(val receta: Extraida, val transcripcion: String)

    /**
     * La cadena de IAs gratis. 1) Gemini ve el vídeo (YouTube directamente por el enlace; el resto se
     * baja en 480p y se sube). 2) Si no hay Gemini o se agota su cupo, se transcribe el audio (Whisper de
     * Groq o, si no, la voz del móvil) y los demás servicios leen los textos. Null si ninguno pudo.
     */
    private suspend fun conIA(ctx: Context, url: String, carpeta: File, duracionS: Int, c: Gemini.Contexto, videoLocal: File? = null): ResultadoIA? {
        val saltar = mutableSetOf<ServicioIA>()
        IA.clave(ServicioIA.GEMINI)?.let { clave ->
            try {
                val bajo = url.lowercase()
                val esYoutube = videoLocal == null && ("youtube." in bajo || "youtu.be" in bajo)
                var r: Extraida? = null
                if (esYoutube) {
                    etapa("Gemini está viendo el vídeo…")
                    r = try {
                        Gemini.deYoutube(clave, url, c) { apuntar(it) }
                    } catch (e: Gemini.Fallo) {
                        if (e.sinCupo) throw e
                        apuntar("· Gemini no abre el enlace de YouTube (${e.message}); se sube el vídeo")
                        null
                    }
                }
                if (r == null) {
                    val video = videoLocal ?: run {
                        etapa("Descargando el vídeo para Gemini…")
                        Video.descargar(url, File(carpeta, "gemini"), audio = false, video = true, alto = 480) { progreso(it) }.video
                    } ?: throw Gemini.Fallo("no se pudo descargar el vídeo")
                    etapa("Subiendo el vídeo a Gemini…")
                    r = Gemini.deVideo(clave, video, c, { apuntar(it) }) { p ->
                        if (p >= 1f) etapa("Gemini está viendo el vídeo…") else progreso(p)
                    }
                }
                if (r.ingredientes.isNotEmpty()) return ResultadoIA(r, "")
                apuntar("· Gemini no ha encontrado ingredientes")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                apuntar("· Gemini: ${e.message}")
                // Con la clave mal o sin receta no merece la pena volver a preguntarle con el texto.
                if (!(e is Gemini.Fallo && e.sinCupo)) saltar += ServicioIA.GEMINI
            }
        }

        if (IA.deTextoDisponibles().none { it !in saltar }) return null
        var transcripcion = ""
        if (c.subtitulos.isBlank()) {
            etapa("Descargando el audio…")
            val wav = runCatching {
                Video.descargar(url, File(carpeta, "audio-ia"), audio = true, video = false) { progreso(it) }.audio
            }.onFailure { if (it is CancellationException) throw it; apuntar("⚠ No se pudo bajar el audio: ${it.message}") }.getOrNull()
            if (wav != null) {
                etapa("Transcribiendo el audio…")
                transcripcion = IA.transcribirGroq(wav) { apuntar(it) }
                    ?: transcribir(ctx, wav, duracionS)?.joinToString(" ").orEmpty()
            }
        }
        etapa("La IA está leyendo la receta…")
        val c2 = if (transcripcion.isBlank()) c else c.copy(textoExtra = "TRANSCRIPCIÓN DE LO QUE SE DICE EN EL VÍDEO:\n$transcripcion")
        val r = IA.recetaDeTexto(c2, { apuntar(it) }, saltar) ?: return null
        return ResultadoIA(r, transcripcion)
    }

    private suspend fun traducirExtraida(e: Extraida): Extraida {
        if (!Ajustes.valor.value.traducir) return e
        val todo = listOf(e.titulo) + e.ingredientes + e.pasos + listOf(e.notas)
        val t = Traductor.alEspanolLineas(todo) { apuntar(it) }
        if (t === todo || t.size != todo.size) return e
        val ni = e.ingredientes.size
        val np = e.pasos.size
        return e.copy(
            titulo = t[0], ingredientes = t.subList(1, 1 + ni), pasos = t.subList(1 + ni, 1 + ni + np), notas = t.last(),
        )
    }

    private data class Lentas(val textoPantalla: String, val deAudio: Extraida?, val textoAudio: String, val dePantalla: Extraida?)

    /** Baja el vídeo una sola vez y saca de él el texto en pantalla y/o el audio transcrito. */
    private suspend fun fuentesLentas(
        ctx: Context, url: String, carpeta: File, audio: Boolean, pantalla: Boolean,
        videoLocal: File? = null, duracionS: Int = 0,
    ): Lentas {
        if (!audio && !pantalla) return Lentas("", null, "", null)

        etapa(if (videoLocal != null) "Preparando el vídeo…" else "Descargando el vídeo…")
        val hayQueBajar = audio || (pantalla && videoLocal == null)
        val medios = if (!hayQueBajar) Video.Medios(null, null) else try {
            Video.descargar(url, File(carpeta, "medios"), audio = audio, video = pantalla && videoLocal == null) { p -> progreso(p) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            apuntar("⚠ No se pudo descargar el vídeo: ${e.message?.lineSequence()?.lastOrNull { it.isNotBlank() } ?: ""}")
            Video.Medios(null, null)
        }
        val video = videoLocal ?: medios.video

        var textoPantalla = ""
        var dePantalla: Extraida? = null
        if (pantalla && video != null) {
            etapa("Leyendo el texto que sale en el vídeo…")
            try {
                val lineas = Traductor.alEspanolLineas(Pantalla.leerVideo(video) { p -> progreso(p) }) { apuntar(it) }
                textoPantalla = lineas.joinToString("\n")
                dePantalla = Extractor.deTextoEscrito(textoPantalla)
                apuntar(if (lineas.isEmpty()) "· No sale texto en el vídeo" else resumen("Texto en pantalla", dePantalla, false))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                apuntar("⚠ No se pudo leer el texto del vídeo: ${e.message}")
            }
        }

        var textoAudio = ""
        var deAudio: Extraida? = null
        val wav = medios.audio
        if (audio && wav != null) {
            val frases = transcribir(ctx, wav, duracionS)
            if (frases != null) {
                textoAudio = frases.joinToString("\n")
                deAudio = Extractor.deHabla(frases)
                apuntar(if (frases.isEmpty()) "· No se entiende nada en el audio" else resumen("Audio", deAudio, false))
            }
        }
        return Lentas(textoPantalla, deAudio, textoAudio, dePantalla)
    }

    /** Voz de Google del móvil si se puede; si no, o si falla, Vosk. Null si no se pudo con ninguno. */
    private suspend fun transcribir(ctx: Context, wav: File, duracionS: Int): List<String>? {
        val (frecuencia, inicio) = Voz.cabeceraWav(wav)
        val segundos = duracionS.takeIf { it > 0 } ?: ((wav.length() - inicio) / (frecuencia * 2L)).toInt()
        if (Ajustes.valor.value.motorVoz == MotorVoz.GOOGLE && VozGoogle.disponible(ctx)) {
            etapa("Escuchando el vídeo (voz de Google)…")
            try {
                val frases = VozGoogle.transcribir(ctx, wav, inicio, frecuencia, segundos) { p -> progreso(p) }
                if (frases.isNotEmpty()) return frases
                apuntar("· La voz de Google no ha entendido nada; se prueba con Vosk")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                apuntar("· Voz de Google no disponible (${e.message}); se usa Vosk")
            }
        }
        if (!Voz.modeloListo(ctx)) {
            etapa("Descargando el reconocimiento de voz en español (${Voz.TAMANO_MB} MB, solo la primera vez)…")
            try {
                Voz.descargarModelo(ctx) { p -> progreso(p) }
                apuntar("✔ Reconocimiento de voz instalado")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                apuntar("⚠ No se pudo bajar el reconocimiento de voz: ${e.message}")
                return null
            }
        }
        etapa("Escuchando el vídeo…")
        return try {
            Voz.transcribir(ctx, wav) { p -> progreso(p) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            apuntar("⚠ No se pudo transcribir el audio: ${e.message}")
            null
        }
    }

    // ------------------------------------------------------------------ archivos del móvil

    private suspend fun importarArchivoInterno(ctx: Context, uri: Uri, tipo: String, nombre: String?): Receta {
        val carpeta = carpetaTemporal(ctx)
        try {
            val tituloPorDefecto = nombre?.substringBeforeLast('.')?.takeIf { it.isNotBlank() && !it.all { c -> c.isDigit() || c == '_' || c == '-' } }
                ?: "Receta del ${DateFormat.getDateInstance(DateFormat.LONG).format(Date())}"

            if (tipo.startsWith("image")) {
                etapa("Leyendo el texto de la imagen…")
                val leidas = Pantalla.leerImagen(ctx, uri)
                var deIa: Extraida? = null
                IA.clave(ServicioIA.GEMINI)?.let { clave ->
                    etapa("Gemini está mirando la imagen…")
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    if (bytes != null) deIa = runCatching {
                        Gemini.deImagen(clave, bytes, when (nombre?.substringAfterLast('.', "")?.lowercase()) { "png" -> "image/png"; "webp" -> "image/webp"; "heic" -> "image/heic"; else -> "image/jpeg" }, Gemini.Contexto(textoExtra = leidas.joinToString("\n"))) { apuntar(it) }
                    }.onFailure { if (it is CancellationException) throw it; apuntar("· Gemini: ${it.message}") }.getOrNull()
                }
                if (deIa == null && IA.hayAlguna() && leidas.isNotEmpty()) {
                    etapa("La IA está leyendo la receta…")
                    deIa = IA.recetaDeTexto(Gemini.Contexto(textoExtra = leidas.joinToString("\n")), { apuntar(it) }, setOf(ServicioIA.GEMINI))
                }
                val lineas = if (deIa != null) leidas else Traductor.alEspanolLineas(leidas) { apuntar(it) }
                val texto = lineas.joinToString("\n")
                val ext = deIa ?: Extractor.deTextoEscrito(texto)
                apuntar(resumen("Imagen", ext, lineas.isEmpty()))
                val id = UUID.randomUUID().toString()
                val foto = File(Almacen.carpetaFotos, "$id.jpg")
                ctx.contentResolver.openInputStream(uri)?.use { e -> foto.outputStream().use { e.copyTo(it) } }
                val titulo = ext.titulo.ifBlank { Extractor.limpiarTitulo(lineas.firstOrNull() ?: tituloPorDefecto) }
                return Receta(
                    id = id, titulo = titulo, categorias = categoriasPara(null, titulo, ext.ingredientes),
                    plataforma = "Imagen", foto = foto.absolutePath, raciones = ext.raciones, tiempo = ext.tiempo,
                    ingredientes = ext.ingredientes, pasos = ext.pasos, notas = ext.notas, textoPantalla = texto,
                )
            }

            // Vídeo del móvil (grabación de pantalla, descargado...).
            etapa("Copiando el vídeo…")
            val video = File(carpeta, "local." + (nombre?.substringAfterLast('.', "mp4") ?: "mp4"))
            ctx.contentResolver.openInputStream(uri)?.use { e -> video.outputStream().use { e.copyTo(it) } }
                ?: error("No se pudo abrir el vídeo")
            val prefs = Ajustes.valor.value
            if (IA.hayAlguna()) {
                val r = conIA(ctx, "file://" + video.absolutePath, carpeta, 0, Gemini.Contexto(titulo = tituloPorDefecto), videoLocal = video)
                if (r != null) {
                    val id = UUID.randomUUID().toString()
                    val foto = File(Almacen.carpetaFotos, "$id.jpg")
                    val titulo = r.receta.titulo.ifBlank { tituloPorDefecto }
                    return Receta(
                        id = id, titulo = titulo, plataforma = "Vídeo del móvil",
                        categorias = categoriasPara(null, titulo, r.receta.ingredientes),
                        foto = if (Pantalla.fotograma(video, foto)) foto.absolutePath else "",
                        raciones = r.receta.raciones, tiempo = r.receta.tiempo, ingredientes = r.receta.ingredientes,
                        pasos = r.receta.pasos, notas = r.receta.notas, textoAudio = r.transcripcion,
                    )
                }
                apuntar("· Ninguna IA ha podido; se usa el método sin IA")
            }
            val lentas = fuentesLentas(
                ctx, "file://" + video.absolutePath, carpeta,
                audio = prefs.audio != Modo.NUNCA, pantalla = prefs.pantalla != Modo.NUNCA, videoLocal = video,
            )
            val final = Extractor.combinar(tituloPorDefecto, listOfNotNull(lentas.dePantalla, lentas.deAudio))
            val id = UUID.randomUUID().toString()
            val foto = File(Almacen.carpetaFotos, "$id.jpg")
            return Receta(
                id = id, titulo = final.titulo, plataforma = "Vídeo del móvil",
                categorias = categoriasPara(null, final.titulo, final.ingredientes),
                foto = if (Pantalla.fotograma(video, foto)) foto.absolutePath else "",
                raciones = final.raciones, tiempo = final.tiempo, ingredientes = final.ingredientes, pasos = final.pasos,
                notas = final.notas, textoAudio = lentas.textoAudio, textoPantalla = lentas.textoPantalla,
            )
        } finally {
            carpeta.deleteRecursively()
        }
    }

    // ------------------------------------------------------------------ utilidades

    private fun crearReceta(
        ctx: Context, existente: Receta?, e: Extraida, url: String, autor: String, plataforma: String, miniatura: String,
        fotoLocal: File? = null, textoDescripcion: String = "", textoSubtitulos: String = "", textoAudio: String = "",
        textoComentarios: String = "", textoPantalla: String = "", webReceta: String = "",
    ): Receta {
        etapa("Emplatando la receta…")
        val id = existente?.id ?: UUID.randomUUID().toString()
        val destinoFoto = File(Almacen.carpetaFotos, "$id.jpg")
        val foto = when {
            fotoLocal != null && runCatching { fotoLocal.copyTo(destinoFoto, overwrite = true) }.isSuccess -> destinoFoto.absolutePath
            descargarImagen(miniatura, destinoFoto) -> destinoFoto.absolutePath
            else -> existente?.foto.orEmpty()
        }
        if (e.vacia) apuntar("⚠ No se ha encontrado la receta: revisa el texto original o usa «Copiar para Claude»")
        return Receta(
            id = id, titulo = e.titulo, autor = autor, url = url, plataforma = plataforma, foto = foto,
            raciones = e.raciones, tiempo = e.tiempo, ingredientes = e.ingredientes, pasos = e.pasos, notas = e.notas,
            textoDescripcion = textoDescripcion, textoSubtitulos = textoSubtitulos, textoAudio = textoAudio,
            textoComentarios = textoComentarios, textoPantalla = textoPantalla, webReceta = webReceta,
            categorias = categoriasPara(existente, e.titulo, e.ingredientes),
            fecha = existente?.fecha ?: System.currentTimeMillis(), favorita = existente?.favorita ?: false,
        )
    }

    /** Al volver a sacar una receta se conservan sus categorías; si es nueva, se adivina una. */
    private fun categoriasPara(existente: Receta?, titulo: String, ingredientes: List<String>): List<String> {
        if (existente != null && existente.categorias.isNotEmpty()) return existente.categorias
        val adivinada = Categorizador.adivinar(titulo, ingredientes)?.takeIf { Categorias.buscar(it) != null }
        if (adivinada != null) apuntar("✔ Categoría: ${Categorias.etiqueta(adivinada)}")
        return listOfNotNull(adivinada)
    }

    private fun descargarImagen(url: String, destino: File): Boolean {
        if (url.isBlank()) return false
        return try {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 15_000
            con.readTimeout = 20_000
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            con.inputStream.use { e -> destino.outputStream().use { e.copyTo(it) } }
            destino.length() > 0
        } catch (e: Exception) {
            Log.w(TAG, "Sin foto", e)
            false
        }
    }

    private fun nombreArchivo(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun carpetaTemporal(ctx: Context) =
        File(ctx.cacheDir, "importar/${UUID.randomUUID()}").apply { mkdirs() }

    private fun resumen(fuente: String, e: Extraida, vacio: Boolean): String = when {
        vacio -> "· $fuente: vacía"
        e.vacia -> "· $fuente: sin receta"
        else -> "✔ $fuente: ${e.ingredientes.size} ingredientes, ${e.pasos.size} pasos"
    }

    private fun etapa(texto: String) = _estado.update { it.copy(etapa = texto, progreso = null) }
    private fun progreso(p: Float) = _estado.update { it.copy(progreso = p) }
    private fun apuntar(linea: String) = _estado.update { it.copy(registro = it.registro + linea) }
}
