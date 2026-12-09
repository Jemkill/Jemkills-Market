package com.catapult.dexteca.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Pagina
import com.catapult.dexteca.datos.Seccion
import com.catapult.dexteca.descarga.Wiki
import com.catapult.dexteca.descarga.bajarAhora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private const val BASE = "https://dexteca.local/"

private enum class Estado { CARGANDO, BAJANDO, FALTA, LISTA }

/** Una página de la wiki, tal cual, en un WebView que lo saca todo del móvil. */
@Composable
fun PantallaArticulo(r: Ruta.Articulo, nav: Navegador) {
    val ctx = LocalContext.current
    val a = remember { Almacen.de(ctx) }
    val alcance = rememberCoroutineScope()
    var estado by remember { mutableStateOf(Estado.CARGANDO) }
    var pagina by remember { mutableStateOf<Pagina?>(null) }
    var html by remember { mutableStateOf<String?>(null) }
    var capitulos by remember { mutableStateOf<List<Pagina>>(emptyList()) }
    val profundidad = remember { nav.profundidad }

    LaunchedEffect(r) {
        var p = withContext(Dispatchers.IO) { r.id?.let { a.pagina(it) } ?: a.buscarTitulo(r.titulo) }
        if (p == null || !p.descargada) {
            estado = Estado.BAJANDO
            val id = bajarAhora(ctx, id = p?.id, titulo = if (p == null) r.titulo else null)
            p = id?.let { withContext(Dispatchers.IO) { a.pagina(it) } }
        }
        if (p == null || !p.descargada) { estado = Estado.FALTA; return@LaunchedEffect }
        pagina = p
        html = withContext(Dispatchers.IO) { a.html(p.id) }
        if (p.seccion == Seccion.GUIAS || p.titulo.startsWith("Guía de")) {
            val principal = p.titulo.substringBefore('/')
            capitulos = withContext(Dispatchers.IO) {
                val sub = a.subpaginas(principal)
                if (sub.isEmpty()) emptyList() else listOfNotNull(a.buscarTitulo(principal)) + sub
            }
        }
        estado = if (html != null) Estado.LISTA else Estado.FALTA
    }

    val titulo = pagina?.titulo ?: r.titulo
    Pantalla(
        titulo.substringAfterLast('/'), nav = nav, grande = false,
        subtitulo = if (titulo.contains('/')) titulo.substringBefore('/') else pagina?.seccion?.titulo,
        acciones = {
            IconButton(onClick = { abrirFuera(ctx, Wiki.WEB + Uri.encode(titulo.replace(' ', '_'), "/:()")) }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Abrir en WikiDex")
            }
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(top = relleno.calculateTopPadding())) {
            if (capitulos.isNotEmpty()) {
                FilaPildoras {
                    capitulos.forEach { c ->
                        Pildora(if (c.titulo.contains('/')) c.titulo.substringAfter('/') else "Inicio", c.id == pagina?.id) {
                            if (c.id != pagina?.id) nav.sustituir(Ruta.Articulo(c.id, c.titulo, r.parte))
                        }
                    }
                }
            }
            when (estado) {
                Estado.CARGANDO, Estado.BAJANDO -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        if (estado == Estado.BAJANDO) Text("Bajando de WikiDex…", Modifier.padding(top = 12.dp))
                    }
                }
                Estado.FALTA -> Vacio(
                    Icons.Rounded.CloudOff, "Esta página no está en el móvil",
                    "No se ha descargado todavía y ahora no se puede bajar (¿sin conexión?).",
                )
                Estado.LISTA -> {
                    val acento = String.format("#%06X", 0xFFFFFF and MaterialTheme.colorScheme.primary.toArgb())
                    VistaWeb(html!!, acento, a, profundidad, nav) { enlace ->
                        alcance.launch {
                            val destino = withContext(Dispatchers.IO) { a.buscarTitulo(enlace) }
                            if (destino != null) nav.abrir(Ruta.Articulo(destino.id, destino.titulo, parteDe(destino.seccion)))
                            else nav.abrir(Ruta.Articulo(null, enlace, r.parte))
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VistaWeb(cuerpo: String, acento: String, a: Almacen, profundidad: Int, nav: Navegador, alEnlace: (String) -> Unit) {
    val ctx = LocalContext.current
    var vista by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose { vista?.let { nav.posiciones[profundidad] = it.scrollY } }
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                webViewClient = Cliente(ctx, a, alEnlace) {
                    val y = nav.posiciones[profundidad] ?: 0
                    if (y > 0) postDelayed({ scrollTo(0, y) }, 150)
                }
                loadDataWithBaseURL(BASE, documento(cuerpo, acento), "text/html", "utf-8", null)
                vista = this
            }
        },
        modifier = Modifier.fillMaxWidth().fillMaxSize(),
    )
}

private class Cliente(
    private val ctx: Context,
    private val a: Almacen,
    private val alEnlace: (String) -> Unit,
    private val alTerminar: () -> Unit,
) : WebViewClient() {
    private var terminada = false

    override fun onPageFinished(view: WebView?, url: String?) {
        if (!terminada) { terminada = true; alTerminar() }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val u = request.url
        if (u.host == "dexteca.local") {
            val ruta = u.path.orEmpty()
            if (ruta.startsWith("/wiki/")) {
                alEnlace(Uri.decode(ruta.removePrefix("/wiki/")).replace('_', ' '))
                return true
            }
            // Un ancla dentro de la misma página («#Movimientos»): la resuelve el propio WebView.
            return ruta.isNotEmpty() && ruta != "/"
        }
        if (u.host?.endsWith("wikidex.net") == true && u.path.orEmpty().startsWith("/wiki/")) {
            alEnlace(Uri.decode(u.path!!.removePrefix("/wiki/")).replace('_', ' '))
            return true
        }
        abrirFuera(ctx, u.toString())
        return true
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val u = request.url
        if (u.host == "dexteca.local" && u.path == "/wikidex.css") {
            return WebResourceResponse("text/css", "utf-8", ctx.assets.open("wikidex.css"))
        }
        if (u.host?.endsWith("wikidexcdn.net") == true) {
            val url = u.toString()
            val f = a.archivoImagen(url)
            if (!f.exists()) {
                // No se bajó todavía: si hay conexión se baja ahora y se queda guardada.
                try {
                    if (Wiki.bajarImagen(url, f)) a.marcarImagen(url, 1)
                } catch (_: IOException) {
                }
            }
            if (f.exists()) return WebResourceResponse(tipoImagen(url), null, f.inputStream())
            return WebResourceResponse("image/png", null, 404, "No descargada", emptyMap(), "".byteInputStream())
        }
        return null
    }
}

private fun tipoImagen(url: String): String {
    val u = url.substringBefore('?').lowercase()
    return when {
        u.endsWith(".jpg") || u.endsWith(".jpeg") -> "image/jpeg"
        u.endsWith(".gif") -> "image/gif"
        u.endsWith(".svg") -> "image/svg+xml"
        u.endsWith(".webp") -> "image/webp"
        else -> "image/png"
    }
}

private fun abrirFuera(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "No hay navegador para abrir el enlace", Toast.LENGTH_SHORT).show()
    }
}

private fun documento(cuerpo: String, acento: String) = """<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="stylesheet" href="${BASE}wikidex.css">
<style>
:root { --acento: $acento; }
html, body { margin: 0; background: #fff; color: #202122; }
body { font-family: sans-serif; font-size: 15px; line-height: 1.5; padding: 10px 14px 48px; overflow-wrap: break-word; }
a { color: var(--acento); text-decoration: none; }
h2, h3, h4 { color: var(--acento); font-weight: 700; border-bottom: 1px solid #e3e6e5; padding-bottom: 3px; margin: 1.3em 0 .5em; }
h2 { font-size: 1.35em; } h3 { font-size: 1.15em; } h4 { font-size: 1.05em; border: 0; }
img { max-width: 100%; height: auto; }
table { max-width: 100%; }
.mw-parser-output > table, .mw-parser-output > div > table { display: block; overflow-x: auto; }
</style></head>
<body class="mediawiki skin-monobook"><div id="content" class="mw-body"><div id="bodyContent" class="mw-body-content">
$cuerpo
</div></div></body></html>"""
