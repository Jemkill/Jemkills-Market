package com.catapult.dexteca.datos

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Partes de WikiDex que se descargan (solo videojuegos). */
enum class Seccion(val titulo: String, val descripcion: String) {
    POKEMON("Pokédex", "Todos los Pokémon con su página completa"),
    MOVIMIENTOS("Movimientos", "Cada movimiento: efecto, potencia y quién lo aprende"),
    HABILIDADES("Habilidades", "Cada habilidad y los Pokémon que la tienen"),
    OBJETOS("Objetos", "Objetos de los videojuegos (sin los del anime ni el manga)"),
    MECANICA("Mecánica", "Tipos, estados, clima, crianza, megaevolución…"),
    JUEGOS("Juegos", "Las páginas de cada videojuego"),
    GUIAS("Guías", "Las guías paso a paso de los juegos"),
    LUGARES("Lugares", "Rutas, ciudades y pueblos de las regiones"),
    /** Páginas sueltas que se bajan al abrir un enlace a algo que no está en ninguna parte. */
    OTRAS("Otras páginas", "Páginas abiertas desde un enlace"),
    ;

    companion object {
        /** Las que se pueden elegir para descargar. */
        val descargables = entries.filter { it != OTRAS }
    }
}

/** Una página de la wiki tal y como la conoce la app. */
data class Pagina(
    val id: Long,
    val titulo: String,
    val seccion: Seccion,
    val orden: String,
    val revision: Long,
    val bajada: Long,
    val tipos: List<String>,
    val generacion: Int,
    val clase: String?,
    val miniatura: String?,
) {
    val descargada get() = bajada > 0
    /** Número de la Pokédex (solo Pokémon). */
    val numero get() = orden.toIntOrNull()
}

data class Recuento(val total: Int, val bajadas: Int)

/**
 * Todo lo descargado: un índice en SQLite y, en archivos, el HTML de cada página (comprimido) y cada imagen.
 */
class Almacen private constructor(private val ctx: Context) : SQLiteOpenHelper(ctx, "dexteca.db", null, 1) {

    val dirPaginas = File(ctx.filesDir, "paginas").apply { mkdirs() }
    val dirImagenes = File(ctx.filesDir, "imagenes").apply { mkdirs() }

    /** Sube cada vez que cambia algo, para que las listas se vuelvan a leer. */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version
    fun avisar() { _version.value = _version.value + 1 }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE paginas (
                id INTEGER PRIMARY KEY, titulo TEXT NOT NULL, clave TEXT NOT NULL, seccion TEXT NOT NULL,
                orden TEXT NOT NULL DEFAULT '', revision INTEGER NOT NULL DEFAULT 0, bajada INTEGER NOT NULL DEFAULT 0,
                tipos TEXT NOT NULL DEFAULT '', gen INTEGER NOT NULL DEFAULT 0, clase TEXT, miniatura TEXT,
                fallos INTEGER NOT NULL DEFAULT 0)""",
        )
        db.execSQL("CREATE INDEX paginas_clave ON paginas(clave)")
        db.execSQL("CREATE INDEX paginas_seccion ON paginas(seccion)")
        db.execSQL("CREATE TABLE redirecciones (clave TEXT PRIMARY KEY, destino TEXT)")
        db.execSQL("CREATE TABLE imagenes (url TEXT PRIMARY KEY, estado INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, antes: Int, ahora: Int) {}

    // ---------- Índice ----------

    /** Añade o actualiza una página del índice sin tocar lo ya descargado. */
    fun registrar(id: Long, titulo: String, seccion: Seccion, revision: Long, orden: String = "") {
        val db = writableDatabase
        val c = db.rawQuery("SELECT seccion FROM paginas WHERE id = ?", arrayOf(id.toString()))
        val existe = c.use { it.moveToFirst() }
        if (!existe) {
            db.insert("paginas", null, ContentValues().apply {
                put("id", id); put("titulo", titulo); put("clave", clave(titulo)); put("seccion", seccion.name)
                put("orden", orden.ifEmpty { titulo }); put("revision", revision)
            })
        } else {
            db.update("paginas", ContentValues().apply {
                put("titulo", titulo); put("clave", clave(titulo)); put("revision", revision)
                if (orden.isNotEmpty()) put("orden", orden)
            }, "id = ?", arrayOf(id.toString()))
        }
    }

    fun pendientes(secciones: Collection<Seccion>, limite: Int = 50): List<Pagina> {
        if (secciones.isEmpty()) return emptyList()
        val enSecciones = secciones.joinToString(",") { "'${it.name}'" }
        return consultar(
            "SELECT * FROM paginas WHERE seccion IN ($enSecciones) AND bajada < revision AND fallos < 3 ORDER BY seccion, orden LIMIT $limite",
        )
    }

    fun guardarPagina(id: Long, revision: Long, html: String, tipos: List<String>, gen: Int, clase: String?, miniatura: String?) {
        GZIPOutputStream(File(dirPaginas, "$id.html.gz").outputStream()).bufferedWriter().use { it.write(html) }
        writableDatabase.update("paginas", ContentValues().apply {
            put("bajada", revision); put("tipos", tipos.joinToString(",")); put("gen", gen)
            put("clase", clase); put("miniatura", miniatura); put("fallos", 0)
        }, "id = ?", arrayOf(id.toString()))
    }

    fun fallo(id: Long) = writableDatabase.execSQL("UPDATE paginas SET fallos = fallos + 1 WHERE id = ?", arrayOf<Any?>(id))

    fun html(id: Long): String? = File(dirPaginas, "$id.html.gz").takeIf { it.exists() }
        ?.let { GZIPInputStream(it.inputStream()).bufferedReader().use { r -> r.readText() } }

    /** Capítulos de una guía («Guía de X/Página 3»…). */
    fun subpaginas(titulo: String): List<Pagina> =
        consultar("SELECT * FROM paginas WHERE titulo LIKE ? ORDER BY orden", "${titulo.replace("%", "")}/%")

    fun paginas(seccion: Seccion): List<Pagina> =
        consultar("SELECT * FROM paginas WHERE seccion = ? ORDER BY orden COLLATE NOCASE", seccion.name)

    fun pagina(id: Long): Pagina? = consultar("SELECT * FROM paginas WHERE id = ?", id.toString()).firstOrNull()

    /** Busca una página por su título (o por una redirección que lleve a ella). */
    fun buscarTitulo(titulo: String): Pagina? {
        val k = clave(titulo)
        consultar("SELECT * FROM paginas WHERE clave = ? LIMIT 1", k).firstOrNull()?.let { return it }
        val destino = readableDatabase.rawQuery("SELECT destino FROM redirecciones WHERE clave = ?", arrayOf(k))
            .use { if (it.moveToFirst()) it.getString(0) else null } ?: return null
        return consultar("SELECT * FROM paginas WHERE clave = ? LIMIT 1", clave(destino)).firstOrNull()
    }

    fun buscar(texto: String, limite: Int = 200): List<Pagina> {
        val k = clave(texto)
        if (k.isBlank()) return emptyList()
        return consultar(
            "SELECT * FROM paginas WHERE clave LIKE ? ORDER BY (clave LIKE ?) DESC, length(titulo) LIMIT $limite",
            "%$k%", "$k%",
        )
    }

    fun recuento(s: Seccion): Recuento = readableDatabase.rawQuery(
        "SELECT COUNT(*), SUM(CASE WHEN bajada > 0 THEN 1 ELSE 0 END) FROM paginas WHERE seccion = ?", arrayOf(s.name),
    ).use { c -> c.moveToFirst(); Recuento(c.getInt(0), c.getInt(1)) }

    // ---------- Redirecciones ----------

    fun guardarRedireccion(desde: String, destino: String) {
        writableDatabase.insertWithOnConflict("redirecciones", null, ContentValues().apply {
            put("clave", clave(desde)); put("destino", destino)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------- Imágenes ----------

    fun anotarImagenes(urls: Collection<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            urls.forEach {
                db.insertWithOnConflict("imagenes", null, ContentValues().apply { put("url", it) }, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun imagenesPendientes(limite: Int = 200): List<String> = readableDatabase.rawQuery(
        "SELECT url FROM imagenes WHERE estado = 0 LIMIT $limite", null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    /** Las imágenes que fallaron por la red (estado 3) se vuelven a intentar en la siguiente descarga. */
    fun reintentarImagenes() = writableDatabase.execSQL("UPDATE imagenes SET estado = 0 WHERE estado = 3")

    fun marcarImagen(url: String, estado: Int) {
        writableDatabase.update("imagenes", ContentValues().apply { put("estado", estado) }, "url = ?", arrayOf(url))
    }

    fun recuentoImagenes(): Recuento = readableDatabase.rawQuery(
        "SELECT COUNT(*), SUM(CASE WHEN estado = 1 THEN 1 ELSE 0 END) FROM imagenes", null,
    ).use { c -> c.moveToFirst(); Recuento(c.getInt(0), c.getInt(1)) }

    /** Archivo de una imagen; la clave es la dirección decodificada, por si el WebView la codifica de otra forma. */
    fun archivoImagen(url: String) = File(dirImagenes, sha1(android.net.Uri.decode(url)))

    /** Espacio ocupado por lo descargado, en bytes. */
    fun ocupado(): Long = (dirPaginas.listFiles().orEmpty() + dirImagenes.listFiles().orEmpty()).sumOf { it.length() }

    /** Borra todo lo descargado (el índice incluido). */
    fun borrarTodo() {
        dirPaginas.deleteRecursively(); dirImagenes.deleteRecursively()
        dirPaginas.mkdirs(); dirImagenes.mkdirs()
        writableDatabase.execSQL("DELETE FROM paginas")
        writableDatabase.execSQL("DELETE FROM redirecciones")
        writableDatabase.execSQL("DELETE FROM imagenes")
        avisar()
    }

    private fun consultar(sql: String, vararg args: String): List<Pagina> =
        readableDatabase.rawQuery(sql, args).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val seccion = runCatching { Seccion.valueOf(c.getString(c.getColumnIndexOrThrow("seccion"))) }.getOrNull() ?: continue
                    add(
                        Pagina(
                            id = c.getLong(c.getColumnIndexOrThrow("id")),
                            titulo = c.getString(c.getColumnIndexOrThrow("titulo")),
                            seccion = seccion,
                            orden = c.getString(c.getColumnIndexOrThrow("orden")),
                            revision = c.getLong(c.getColumnIndexOrThrow("revision")),
                            bajada = c.getLong(c.getColumnIndexOrThrow("bajada")),
                            tipos = c.getString(c.getColumnIndexOrThrow("tipos")).split(',').filter { it.isNotBlank() },
                            generacion = c.getInt(c.getColumnIndexOrThrow("gen")),
                            clase = c.getString(c.getColumnIndexOrThrow("clase")),
                            miniatura = c.getString(c.getColumnIndexOrThrow("miniatura")),
                        ),
                    )
                }
            }
        }

    companion object {
        @Volatile private var instancia: Almacen? = null
        fun de(ctx: Context): Almacen = instancia ?: synchronized(this) {
            instancia ?: Almacen(ctx.applicationContext).also { instancia = it }
        }

        /** «Ruta 1 (Kanto)» → «ruta 1 (kanto)», sin tildes y con espacios en vez de guiones bajos. */
        fun clave(titulo: String): String {
            val t = titulo.replace('_', ' ').trim().lowercase()
            return Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        }

        fun sha1(s: String): String =
            MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
