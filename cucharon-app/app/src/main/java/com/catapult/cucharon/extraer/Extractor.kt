package com.catapult.cucharon.extraer

import com.catapult.cucharon.extraer.Texto.normalizar
import com.catapult.cucharon.extraer.Texto.palabras

/** Lo que se ha podido sacar de un texto. */
data class Extraida(
    val titulo: String = "",
    val raciones: String = "",
    val tiempo: String = "",
    val ingredientes: List<String> = emptyList(),
    val pasos: List<String> = emptyList(),
    val notas: String = "",
) {
    /** Tiene pinta de receta completa: con esto no hace falta mirar más fuentes. */
    val completa: Boolean get() = ingredientes.size >= 3 && pasos.size >= 2
    val vacia: Boolean get() = ingredientes.isEmpty() && pasos.isEmpty()
}

/**
 * Saca la receta de texto en español con reglas, sin IA:
 * - [deTextoEscrito]: descripciones, comentarios, texto en pantalla, la respuesta de Claude...
 *   Busca apartados («Ingredientes», «Preparación»...) y, si no los hay, reconoce las líneas
 *   que parecen ingredientes (cantidad + unidad) o pasos (verbos de cocina).
 * - [deHabla]: transcripciones y subtítulos automáticos (sin puntuación). Busca «doscientos
 *   gramos de harina», «dos huevos», «una pizca de sal»... y trocea lo que se dice en pasos.
 */
object Extractor {

    private enum class Apartado { NINGUNO, TITULO, INGREDIENTES, PASOS, NOTAS, RACIONES, TIEMPO }

    private val cabeceras: List<Pair<Apartado, List<String>>> = listOf(
        Apartado.TITULO to listOf("titulo", "nombre de la receta"),
        Apartado.INGREDIENTES to listOf(
            "ingredientes", "ingrediente", "ingredients", "lo que necesitas", "que necesitas",
            "vas a necesitar", "necesitas", "necesitaras", "necesitamos", "lista de la compra",
        ),
        Apartado.PASOS to listOf(
            "preparacion", "elaboracion", "pasos", "paso a paso", "instrucciones", "procedimiento",
            "modo de preparacion", "modo de hacerlo", "como se hace", "como hacerlo", "como lo hago",
            "receta", "method", "steps", "directions", "instructions", "preparation",
        ),
        Apartado.NOTAS to listOf("notas", "nota", "consejos", "consejo", "tips", "tip", "trucos", "truco", "notes"),
        Apartado.RACIONES to listOf("raciones", "racion", "porciones", "comensales", "rinde", "servings"),
        Apartado.TIEMPO to listOf("tiempo", "tiempo total", "tiempo de preparacion", "duracion", "time"),
    )

    // Unidades: palabra normalizada → cómo se escribe en el ingrediente.
    private val unidades: Map<String, String> = buildMap {
        listOf("g", "gr", "grs", "gramo", "gramos", "gms").forEach { put(it, "g") }
        listOf("kg", "kilo", "kilos", "kilogramo", "kilogramos").forEach { put(it, "kg") }
        listOf("ml", "mililitro", "mililitros").forEach { put(it, "ml") }
        listOf("cl", "centilitro", "centilitros").forEach { put(it, "cl") }
        listOf("l", "lt", "litro", "litros").forEach { put(it, "l") }
        listOf("oz", "onza", "onzas").forEach { put(it, "oz") }
        listOf(
            "cucharada", "cucharadas", "cda", "cdas", "cucharadita", "cucharaditas", "cdta", "cdtas", "cdita",
            "taza", "tazas", "vaso", "vasos", "vasito", "vasitos", "pizca", "pizcas", "pellizco", "chorro",
            "chorros", "chorrito", "chorritos", "punado", "punados", "diente", "dientes", "lata", "latas",
            "sobre", "sobres", "rodaja", "rodajas", "loncha", "lonchas", "lamina", "laminas", "hoja", "hojas",
            "ramita", "ramitas", "rama", "ramas", "trozo", "trozos", "unidad", "unidades", "paquete", "paquetes",
            "bote", "botes", "tarrina", "tarrinas", "cucharon", "cucharones", "filete", "filetes", "poco", "pocos",
            "cubo", "cubos", "pastilla", "pastillas", "manojo", "manojos", "yema", "yemas", "clara", "claras",
            "tableta", "tabletas", "barra", "barras", "bola", "bolas", "lb", "libra", "libras", "cup", "cups",
            "tbsp", "tsp",
        ).forEach { put(it, it) }
    }

    /** Alimentos habituales (normalizados, en singular): sirven para reconocer «dos huevos» o «sal». */
    private val alimentos: Set<String> = """
        huevo harina azucar sal pimienta aceite oliva mantequilla margarina leche nata crema queso tomate cebolla
        cebolleta ajo patata papa zanahoria pimiento calabacin berenjena calabaza puerro apio pepino lechuga
        espinaca brocoli coliflor col repollo champinon seta alcachofa esparrago guisante judia alubia garbanzo
        lenteja maiz arroz pasta espagueti macarron fideo tallarin lasana pan levadura bicarbonato maicena
        chocolate cacao vainilla canela nuez almendra avellana pistacho cacahuete coco avena miel sirope limon
        lima naranja platano manzana pera fresa frambuesa arandano mango pina melocoton uva kiwi yogur
        perejil cilantro oregano albahaca romero tomillo laurel comino pimenton curry curcuma jengibre nuez
        moscada guindilla cayena jamon bacon beicon panceta chorizo salchicha pollo pechuga muslo carne ternera
        cerdo cordero picada hamburguesa atun salmon merluza bacalao gamba langostino calamar mejillon almeja
        sepia pulpo vinagre mostaza mayonesa ketchup soja caldo vino cerveza agua hielo gelatina galleta
        bizcocho mozzarella parmesano cheddar ricotta mascarpone requeson tofu aguacate aceituna alcaparra
        sesamo chia quinoa wrap hojaldre obleas
    """.trim().split(Regex("\\s+")).toSet()

    // Verbos de cocina (principio de la palabra normalizada).
    private val verbos = listOf(
        "anad", "agreg", "mezcl", "batir", "batim", "bate", "bati", "cort", "picar", "picam", "pica ", "horne",
        "cocin", "cocer", "cocem", "cuec", "calent", "calient", "freir", "frie", "freim", "frit", "sofri",
        "sofre", "salte", "hervi", "hierv", "remov", "remuev", "retir", "coloc", "vert", "viert",
        "incorpor", "amas", "estir", "enroll", "escurr", "pela", "pelam", "pelar", "rall", "tritur", "licu",
        "sazon", "dora", "doram", "dorar", "reserv", "emplat", "decor", "espolvor", "integr", "precalent",
        "unta", "untam", "untar", "servi", "sirv", "refriger", "congel", "enfri", "marin", "rehog", "aplast",
        "rellen", "cubr", "cubrim", "tost", "derrit", "fund", "exprim", "lava", "lavam", "agita", "envuel",
        "envolv", "mete", "meter", "metem", "saca", "sacar", "sacam", "junta", "juntar", "juntam", "deja",
        "dejar", "dejam", "pon", "echa", "echar", "echam", "tapa", "tapam", "tapar", "cuaj", "gratin",
        "templ", "enharin", "reboz", "empan", "desmold", "engras", "extend", "distribu", "trocea", "pique",
        "pica", "cuela", "colar", "filtr", "machac", "macer", "repos", "monta", "montar", "montam",
        "remoj", "hidrat", "air fryer", "freidora", "horno", "sarten", "olla", "cazo",
    )

    /** Unidades que, sin un alimento conocido detrás, no bastan para decir que es un ingrediente. */
    private val unidadesVagas = setOf(
        "poco", "pocos", "trozo", "trozos", "bola", "bolas", "barra", "barras", "hoja", "hojas", "rama", "ramas",
        "cubo", "cubos", "sobre", "sobres", "unidad", "unidades", "filete", "filetes", "lamina", "laminas",
    )

    private val paradas = setOf(
        "y", "o", "con", "en", "que", "para", "por", "a", "al", "lo", "la", "las", "los", "el", "se", "le",
        "muy", "bien", "este", "esta", "ese", "esa", "esto", "eso", "porque", "pero", "si", "cuando", "luego",
        "despues", "ahora", "tambien", "mas", "ya", "nos", "vamos", "hay", "es", "son", "un", "una", "unos",
        "unas", "del", "mi", "tu", "su", "sus", "me", "te", "como", "sin", "hasta", "tiene", "tienen", "va",
        "van", "vez", "veces", "minutos", "minuto", "horas", "hora", "segundos", "grados", "aqui", "asi", "todo",
        "toda", "todos", "todas", "poco", "mucho", "mucha", "otro", "otra", "cada", "medio", "media",
    )

    private val basura = listOf(
        "http", "www.", "suscrib", "sigueme", "siguenos", "link en", "enlace en", "enlace a", "dale like",
        "dale a like", "comenta", "comparte", "patreon", "codigo de descuento", "codigo descuento",
        "instagram", "tiktok", "youtube", "facebook", "musica", "music", "colaboracion", "publicidad",
        "afiliado", "amazon", "descuento", "sorteo", "activa la campanita", "guardala", "guardatela",
        "guarda esta", "guarda la receta", "receta completa en", "mas recetas", "nuevo video",
    )

    private val numeracionPaso = Regex("^\\s*(paso\\s*)?\\d{1,2}\\s*[\\.\\)\\-:º°]\\s*", RegexOption.IGNORE_CASE)
    private val numeroTecla = Regex("^\\s*\\d{1,2}\\uFE0F?\\u20E3\\s*")
    private val hashtags = Regex("[#@][\\p{L}\\p{N}_.]+")
    private val markdown = Regex("[*_`]+|^#+\\s*")
    private val vinieta = Regex("^[\\s\\-–—•·*+>✓✔☑▪▫◦●○■□►▶→~]+")
    private val cantidadDelante = Regex("^(\\d+([.,/]\\d+)?|[½¼¾⅓⅔]|\\d+\\s*[½¼¾])\\s*(\\p{L}|$)")
    private val alGusto = Regex("\\b(al gusto|c/?s|cantidad necesaria|lo que admita|opcional)\\b")

    // ------------------------------------------------------------------ texto escrito

    fun deTextoEscrito(texto: String): Extraida {
        var titulo = ""
        var raciones = ""
        var tiempo = ""
        val ingredientes = mutableListOf<String>()
        val pasos = mutableListOf<String>()
        val notas = mutableListOf<String>()
        val sueltosIng = mutableListOf<String>()
        val sueltosPasos = mutableListOf<String>()
        var apartado = Apartado.NINGUNO

        for (bruta in texto.lines()) {
            val linea = markdown.replace(bruta, "").replace(hashtags, " ").replace(Regex("\\s+"), " ").trim()
            if (linea.isEmpty() || esBasura(linea)) continue

            val cabecera = cabecera(linea)
            if (cabecera != null) {
                apartado = cabecera.first
                val resto = cabecera.second
                if (resto.isBlank()) continue
                when (apartado) {
                    Apartado.TITULO -> { titulo = limpiar(resto); apartado = Apartado.NINGUNO; continue }
                    Apartado.RACIONES -> { raciones = limpiar(resto); apartado = Apartado.NINGUNO; continue }
                    Apartado.TIEMPO -> { tiempo = limpiar(resto); apartado = Apartado.NINGUNO; continue }
                    else -> procesar(resto, apartado, ingredientes, pasos, notas, deCabecera = true)
                }
                continue
            }

            if (raciones.isEmpty()) buscarRaciones(linea)?.let { raciones = it }
            if (tiempo.isEmpty() && "tiempo" in normalizar(linea)) buscarTiempo(linea)?.let { tiempo = it }

            when (apartado) {
                Apartado.NINGUNO, Apartado.TITULO, Apartado.RACIONES, Apartado.TIEMPO -> {
                    val limpia = limpiar(linea)
                    when {
                        esIngrediente(linea) -> sueltosIng += limpia
                        esPaso(linea) -> sueltosPasos += quitarNumeracion(limpia)
                    }
                }
                else -> procesar(linea, apartado, ingredientes, pasos, notas)
            }
        }

        val ingFinal = if (ingredientes.isNotEmpty()) ingredientes else sueltosIng.takeIf { it.size >= 2 }.orEmpty()
        val pasosFinal = if (pasos.isNotEmpty()) pasos else sueltosPasos
        return Extraida(
            titulo = titulo,
            raciones = raciones,
            tiempo = tiempo,
            ingredientes = sinRepetir(ingFinal),
            pasos = sinRepetir(pasosFinal),
            notas = notas.joinToString("\n"),
        )
    }

    private fun procesar(
        linea: String, apartado: Apartado,
        ingredientes: MutableList<String>, pasos: MutableList<String>, notas: MutableList<String>,
        deCabecera: Boolean = false,
    ) {
        when (apartado) {
            Apartado.INGREDIENTES -> {
                // Un paso numerado en mitad de los ingredientes: el autor no puso «Preparación».
                if ((numeracionPaso.containsMatchIn(linea) || numeroTecla.containsMatchIn(linea)) && esPaso(linea) && linea.length > 40) {
                    pasos += quitarNumeracion(limpiar(linea))
                    return
                }
                val limpia = limpiar(linea)
                // «Ingredientes: 2 huevos, 200 g de harina, sal» (pero «- 200 g de harina, tamizada» es uno solo)
                val conVinieta = vinieta.containsMatchIn(linea) || !linea.first().isLetterOrDigit()
                val trozos = limpia.split(Regex(",|;| \\+ ")).map { it.trim() }.filter { it.isNotEmpty() }
                val minimo = if (deCabecera) 2 else 3
                if (!conVinieta && trozos.size >= minimo && trozos.all { it.length <= 45 }) ingredientes += trozos.map { limpiar(it) }
                else ingredientes += limpia
            }
            Apartado.PASOS -> {
                val limpia = quitarNumeracion(limpiar(linea))
                if (limpia.length > 160) pasos += partirFrases(limpia) else pasos += limpia
            }
            Apartado.NOTAS -> notas += limpiar(linea)
            else -> Unit
        }
    }

    private fun cabecera(linea: String): Pair<Apartado, String>? {
        val dosPuntos = linea.indexOf(':')
        val cabeza = if (dosPuntos in 1..40) linea.substring(0, dosPuntos) else linea
        val resto = if (dosPuntos in 1..40) linea.substring(dosPuntos + 1).trim() else ""
        val p = palabras(Texto.sinEmojis(cabeza))
        if (p.isEmpty() || p.size > 6) return null
        if (dosPuntos !in 1..40 && p.size > 4) return null
        val unida = p.joinToString(" ")
        for ((apartado, claves) in cabeceras) {
            for (clave in claves) {
                if (unida == clave || unida.startsWith("$clave ")) {
                    // «Receta» suelta sin dos puntos suele ser el título, no la cabecera de los pasos.
                    if (clave == "receta" && dosPuntos !in 1..40) return null
                    // «Tiempo: 30 min» sí; «Tiempo de horno 20 minutos» es un paso.
                    return apartado to resto
                }
            }
        }
        return null
    }

    private fun esBasura(linea: String): Boolean {
        val n = normalizar(linea)
        if (basura.any { it in n }) return true
        val sinSimbolos = Texto.sinEmojis(linea).trim()
        return sinSimbolos.count { it.isLetterOrDigit() } < 2
    }

    fun esIngrediente(linea: String): Boolean {
        val limpia = limpiar(linea)
        if (limpia.length > 80 || limpia.endsWith(":")) return false
        val n = normalizar(limpia)
        val p = palabras(limpia)
        if (p.isEmpty()) return false
        if (esPaso(limpia) && p.size > 7) return false
        if (cantidadDelante.containsMatchIn(n)) return true
        if (Texto.leerCantidad(p, 0)?.let { !it.soloUn || p.getOrNull(1)?.let { s -> s in unidades || singular(s) in alimentos } == true } == true) return true
        if (alGusto.containsMatchIn(n)) return true
        if (p.any { it in unidades && it.length > 2 } && p.size <= 8) return true
        // Viñeta corta con un alimento: «• Sal», «🧈 Mantequilla».
        val conVinieta = vinieta.containsMatchIn(linea) || !linea.trim().first().isLetterOrDigit()
        return conVinieta && p.size <= 5 && p.any { singular(it) in alimentos }
    }

    fun esPaso(linea: String): Boolean {
        val p = palabras(linea)
        if (p.size < 4) return false
        val n = " " + p.joinToString(" ") + " "
        return verbos.any { v -> n.contains(" $v") }
    }

    // ------------------------------------------------------------------ habla

    private val conectores = setOf(
        "luego", "despues", "ahora", "primero", "entonces", "finalmente", "seguidamente", "posteriormente",
        "mientras", "cuando", "continuacion", "ultimo",
    )

    /**
     * Para transcripciones y subtítulos automáticos (sin puntos ni comas).
     * [segmentos]: los trozos tal y como llegan (frases del reconocedor o líneas de subtítulos).
     */
    fun deHabla(segmentos: List<String>): Extraida {
        val texto = segmentos.joinToString(" ")
        val p = palabras(texto)
        // Las mismas palabras con sus tildes y eñes, para enseñarlas (se separan igual).
        val o = texto.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.takeIf { it.size == p.size } ?: p
        val ingredientes = ingredientesHablados(p, o)
        val pasos = trocear(p)
            .filter { r -> r.last - r.first + 1 >= 5 && esPaso(p.slice(r).joinToString(" ")) }
            .map { r -> Texto.capitalizar(o.slice(r).joinToString(" ")) + "." }
        val raciones = buscarRaciones(texto).orEmpty()
        return Extraida(raciones = raciones, ingredientes = ingredientes, pasos = sinRepetir(pasos))
    }

    /** Parte el texto hablado en frases: antes de cada conector («luego», «después»...) o cada ~30 palabras. */
    private fun trocear(p: List<String>): List<IntRange> {
        val trozos = mutableListOf<IntRange>()
        var inicio = 0
        for ((i, w) in p.withIndex()) {
            val tam = i - inicio
            val corta = (w in conectores && tam >= 4) ||
                (w == "y" && p.getOrNull(i + 1) in conectores && tam >= 4) ||
                tam >= 30
            if (corta && !(p.getOrNull(i - 1) == "y" && w in conectores)) {
                trozos += inicio until i
                inicio = i
            }
        }
        if (inicio < p.size) trozos += inicio until p.size
        return trozos
    }

    private fun ingredientesHablados(p: List<String>, o: List<String>): List<String> {
        val encontrados = mutableListOf<String>()
        val claves = mutableSetOf<String>()
        var i = 0
        while (i < p.size) {
            val cantidad = Texto.leerCantidad(p, i)
            if (cantidad == null) { i++; continue }
            var j = i + cantidad.palabras
            val unidad = p.getOrNull(j)?.let { unidades[it] }
            if (unidad != null) j++
            if (p.getOrNull(j) == "de") j++
            val nombre = mutableListOf<String>()
            val inicioNombre = j
            while (j < p.size && nombre.size < 3) {
                val w = p[j]
                if (w in paradas || w in conectores || w in unidades || Texto.esPalabraNumero(w) || w.toDoubleOrNull() != null) break
                if (w == "de") {
                    val sig = p.getOrNull(j + 1)
                    if (nombre.isNotEmpty() && sig != null && sig !in paradas && !Texto.esPalabraNumero(sig)) {
                        nombre += w; j++; continue
                    }
                    break
                }
                nombre += w
                j++
            }
            if (nombre.lastOrNull() == "de") nombre.removeAt(nombre.lastIndex)
            val mostrar = o.subList(inicioNombre, inicioNombre + nombre.size).joinToString(" ")
            val conAlimento = nombre.any { singular(it) in alimentos }
            val valida = nombre.isNotEmpty() && (
                (unidad != null && (conAlimento || unidad !in unidadesVagas)) ||
                    conAlimento && (nombre.size == 1 || singular(nombre[0]) in alimentos)
                )
            if (!valida) { i++; continue }
            val clave = singular(nombre.firstOrNull { singular(it) in alimentos } ?: nombre[0])
            if (clave !in claves) {
                claves += clave
                val texto = when {
                    unidad == "poco" || unidad == "pocos" -> "Un poco de $mostrar"
                    unidad != null -> "${cantidad.texto()} $unidad de $mostrar"
                    else -> "${cantidad.texto()} $mostrar"
                }
                encontrados += Texto.capitalizar(texto)
            }
            i = j
        }
        // Lo que se nombra sin cantidad («sal», «pimienta», «un chorro de aceite» ya está arriba).
        for ((k, w) in p.withIndex()) {
            val s = singular(w)
            if (s !in alimentos || s in claves || encontrados.any { singular(palabras(it).lastOrNull() ?: "") == s }) continue
            if (encontrados.any { e -> palabras(e).any { singular(it) == s } }) continue
            // «aceite de oliva», «queso rallado», «pan rallado»
            val siguiente = p.getOrNull(k + 1)
            val nombre = when {
                siguiente == "de" && p.getOrNull(k + 2)?.let { singular(it) in alimentos } == true -> "${o[k]} de ${o[k + 2]}"
                siguiente in setOf("rallado", "rallada", "molida", "molido", "picada", "picado", "fresco", "fresca", "virgen", "extra") -> "${o[k]} ${o[k + 1]}"
                else -> o[k]
            }
            claves += s
            encontrados += Texto.capitalizar(nombre)
        }
        return encontrados
    }

    // ------------------------------------------------------------------ combinar fuentes

    /**
     * Junta lo sacado de varias fuentes, de más fiable a menos (web de la receta, descripción,
     * comentarios del autor, texto en pantalla, subtítulos, audio).
     */
    fun combinar(tituloVideo: String, partes: List<Extraida>): Extraida {
        val utiles = partes.filterNot { it.vacia && it.titulo.isBlank() }
        fun mejor(lista: (Extraida) -> List<String>, minimo: Int): List<String> =
            utiles.firstOrNull { lista(it).size >= minimo }?.let(lista)
                ?: utiles.maxByOrNull { lista(it).size }?.let(lista).orEmpty()

        val titulo = utiles.firstOrNull { it.titulo.isNotBlank() }?.titulo ?: limpiarTitulo(tituloVideo)
        return Extraida(
            titulo = titulo,
            raciones = utiles.firstOrNull { it.raciones.isNotBlank() }?.raciones.orEmpty(),
            tiempo = utiles.firstOrNull { it.tiempo.isNotBlank() }?.tiempo.orEmpty(),
            ingredientes = mejor({ it.ingredientes }, 3),
            pasos = mejor({ it.pasos }, 2),
            notas = utiles.map { it.notas }.filter { it.isNotBlank() }.distinct().joinToString("\n"),
        )
    }

    /** Los títulos de TikTok suelen ser la descripción entera: se queda con la primera frase, sin hashtags. */
    fun limpiarTitulo(titulo: String): String {
        var t = Texto.sinEmojis(titulo).replace(hashtags, " ").replace(Regex("\\s+"), " ").trim()
        t = t.replace(Regex("(?i)\\s*[|\\-–]\\s*(shorts?|receta fácil|recetas)\\s*$"), "").trim()
        if (t.length > 60) {
            val corte = t.indexOfAny(charArrayOf('.', '!', '?', '\n', '|', ':'))
            t = if (corte in 10..60) t.substring(0, corte) else t.take(60).substringBeforeLast(' ') + "…"
        }
        t = t.trim(' ', '-', '|', ':', ',')
        return if (t.isBlank()) "Receta sin título" else Texto.capitalizar(t)
    }

    // ------------------------------------------------------------------ utilidades

    private fun buscarRaciones(texto: String): String? {
        val n = normalizar(texto)
        Regex("para (\\d+|[a-z]+)( o (\\d+|[a-z]+))? (personas|raciones|porciones|comensales)").find(n)?.let { m ->
            val c = Texto.leerCantidad(listOf(m.groupValues[1]), 0) ?: return@let
            if (c.valor in 1.0..40.0) return "${c.texto()} ${m.groupValues[4]}"
        }
        Regex("(\\d+) (raciones|porciones|personas|unidades)").find(n)?.let { return "${it.groupValues[1]} ${it.groupValues[2]}" }
        return null
    }

    private fun buscarTiempo(texto: String): String? {
        val n = normalizar(texto)
        val partes = Regex("(\\d+)\\s*(horas?|h|minutos?|mins?|min)\\b").findAll(n).map { m ->
            val u = if (m.groupValues[2].startsWith("h")) "h" else "min"
            "${m.groupValues[1]} $u"
        }.toList()
        return partes.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun limpiar(linea: String): String {
        var s = linea.replace(hashtags, " ")
        s = numeroTecla.replace(s, "")
        // Quita viñetas y emojis del principio («🥚 2 huevos», «- sal»), pero no las cifras.
        s = vinieta.replace(s, "")
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (Character.isLetterOrDigit(cp) || cp == '½'.code || cp == '¼'.code || cp == '¾'.code || cp == '('.code || cp == '¿'.code || cp == '¡'.code) break
            i += Character.charCount(cp)
        }
        s = s.substring(i)
        s = Texto.sinEmojis(s).replace(Regex("\\s+"), " ").trim().trimEnd(',', ';', '.', '-', '·').trim()
        return Texto.capitalizar(s)
    }

    private fun quitarNumeracion(s: String): String = Texto.capitalizar(numeracionPaso.replace(numeroTecla.replace(s, ""), "").trim())

    private fun partirFrases(s: String): List<String> =
        s.split(Regex("(?<=[.!?])\\s+(?=[A-ZÁÉÍÓÚÑ¿¡])"))
            .map { it.trim() }
            .fold(mutableListOf<String>()) { acc, f ->
                if (acc.isNotEmpty() && (acc.last().length < 25 || f.length < 25)) acc[acc.lastIndex] = acc.last() + " " + f
                else acc += f
                acc
            }

    private fun sinRepetir(lista: List<String>): List<String> {
        val vistos = mutableSetOf<String>()
        return lista.filter { it.isNotBlank() && vistos.add(normalizar(it).filter(Char::isLetterOrDigit)) }
    }

    /** Singular aproximado para comparar con la lista de alimentos. */
    private fun singular(w: String): String = when {
        w in alimentos -> w
        w.endsWith("ones") && w.dropLast(2) in alimentos -> w.dropLast(2)
        w.endsWith("es") && w.dropLast(2) in alimentos -> w.dropLast(2)
        w.endsWith("s") && w.dropLast(1) in alimentos -> w.dropLast(1)
        w.endsWith("ces") -> w.dropLast(3) + "z"
        else -> w
    }
}
