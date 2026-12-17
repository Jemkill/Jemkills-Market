package com.catapult.cucharon.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.importar.Importador
import kotlinx.coroutines.delay
import org.json.JSONArray

/**
 * Guardados de TikTok: la web de TikTok dentro de la app, con la sesión del usuario guardada en las cookies
 * del WebView. La app no ve la contraseña (se escribe en la página de TikTok) ni usa ninguna API: solo lee
 * los enlaces de vídeo que hay en la página abierta para importarlos.
 * Se usa la versión de escritorio porque la web móvil de TikTok no enseña los Favoritos y empuja a la app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PantallaTikTok() {
    val ctx = LocalContext.current
    val recetas by Almacen.recetas.collectAsState()
    val estado by Importador.estado.collectAsState()
    var web by remember { mutableStateOf<WebView?>(null) }
    var url by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(0) }
    var visibles by remember { mutableStateOf(emptyList<String>()) }
    var menu by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf<List<String>?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }

    // Lo que ya está en el recetario o en la cola (por el número del vídeo), para marcarlo y no repetirlo.
    val yaImportados = remember(recetas) { Importador.clavesImportadas() }
    val enCola = remember(estado) { Importador.clavesEnCola() }
    val nuevos = visibles.filter { Importador.claveVideo(it).let { c -> c !in yaImportados && c !in enCola } }
    val videoAbierto = url.takeIf { idVideo(it) != null }
    val estadoAbierto = videoAbierto?.let { Importador.claveVideo(it) }?.let {
        when (it) {
            in yaImportados -> "✔ Este vídeo ya está en tu recetario."
            in enCola -> "⏳ Este vídeo se está importando o espera en la cola."
            else -> null
        }
    }

    // Cada 2 s, qué vídeos hay en la página (la cuadrícula de Favoritos se carga al bajar) y se marcan
    // los que ya están en Chup Chup.
    LaunchedEffect(web, yaImportados, enCola) {
        val w = web ?: return@LaunchedEffect
        val ids = { claves: Set<String> -> JSONArray(claves.filter { it.startsWith("tiktok:") }.map { it.removePrefix("tiktok:") }).toString() }
        val marcar = JS_MARCAR.replace("%IMPORTADOS%", ids(yaImportados)).replace("%COLA%", ids(enCola))
        while (true) {
            w.evaluateJavascript(JS_ALTO, null)
            w.evaluateJavascript(marcar, null)
            w.evaluateJavascript(JS_ENLACES) { r ->
                visibles = runCatching {
                    val a = JSONArray(JSONArray("[$r]").getString(0))
                    (0 until a.length()).map { a.getString(it) }
                }.getOrDefault(emptyList())
            }
            delay(2000)
        }
    }

    BackHandler(enabled = web?.canGoBack() == true) { web?.goBack() }
    DisposableEffect(Unit) { onDispose { CookieManager.getInstance().flush() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Guardados de TikTok")
                        Text(
                            url.removePrefix("https://").removePrefix("www."), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
                },
                actions = {
                    IconButton(onClick = { web?.loadUrl(PERFIL) }) { Icon(Icons.Default.Bookmarks, "Mi perfil") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Más") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Recargar") }, leadingIcon = { Icon(Icons.Default.Refresh, null) },
                            onClick = { menu = false; web?.reload() },
                        )
                        DropdownMenuItem(
                            text = { Text("Cerrar sesión") }, leadingIcon = { Icon(Icons.Default.Logout, null) },
                            onClick = {
                                menu = false
                                CookieManager.getInstance().removeAllCookies { web?.loadUrl(INICIO) }
                                web?.clearCache(true)
                            },
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    val conGoogle = "accounts.google.com" in url || "facebook.com" in url || "appleid.apple.com" in url
                    if (conGoogle) {
                        Text(
                            "Google (y a veces Facebook o Apple) no deja iniciar sesión dentro de otras apps. Vuelve y " +
                                "elige «Usar teléfono, correo o nombre de usuario»: con el teléfono te llega un código " +
                                "por SMS, sin contraseña.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = { web?.loadUrl(INICIO) }) { Text("Volver al inicio de sesión de TikTok") }
                    } else if (estadoAbierto != null) {
                        Text(estadoAbierto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text(
                            "Entra en tu cuenta, pulsa el icono de marcador (tu perfil) y abre la pestaña «Favoritos». " +
                                "Los que ya tienes salen marcados «✔ En Chup Chup». Baja para que se carguen más.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                videoAbierto?.let {
                                    Importador.importarEnlace(ctx, it)
                                    aviso = if (estadoAbierto != null) "Se importa otra vez." else "Añadida a la cola."
                                }
                            },
                            enabled = videoAbierto != null, modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                            Text(if (estadoAbierto != null) "Otra vez" else "Este vídeo")
                        }
                        OutlinedButton(
                            onClick = { confirmar = nuevos }, enabled = nuevos.isNotEmpty(), modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                            Text(if (nuevos.isEmpty()) "Todos" else "Todos (${nuevos.size})")
                        }
                    }
                    aviso?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        LaunchedEffect(it) { delay(3000); aviso = null }
                    }
                }
            }
        },
    ) { relleno ->
        Column(Modifier.fillMaxSize().padding(relleno)) {
            if (cargando in 1..99) LinearProgressIndicator({ cargando / 100f }, Modifier.fillMaxWidth())
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    WebView(c).apply {
                        // Sin esto, AndroidView pone WRAP_CONTENT y Chromium calcula «100vh» como 0: la web de
                        // TikTok (que mide todo con vh) sale en negro salvo la cabecera.
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.userAgentString = AGENTE_ESCRITORIO
                        webViewClient = object : WebViewClient() {
                            // Solo webs: nada de saltar a la app de TikTok ni a la tienda.
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val esquema = request.url.scheme.orEmpty()
                                return esquema != "http" && esquema != "https"
                            }

                            override fun onPageStarted(view: WebView, u: String, favicon: Bitmap?) { url = u }
                            override fun onPageFinished(view: WebView, u: String) { view.evaluateJavascript(JS_ALTO, null) }
                            override fun doUpdateVisitedHistory(view: WebView, u: String, isReload: Boolean) { url = u }
                        }
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView, p: Int) { cargando = p }
                        }
                        // Cargar ya colocado en pantalla: si no, la web cree que mide 0 de alto.
                        post { loadUrl(INICIO) }
                        web = this
                    }
                },
            )
        }
    }

    confirmar?.let { lista ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Importar ${lista.size} vídeos") },
            text = {
                Text(
                    "Se sacan uno tras otro en segundo plano, aunque bloquees el móvil. " +
                        (if (visibles.size > lista.size) "Los ${visibles.size - lista.size} que ya tienes (marcados) se saltan. " else "") +
                        "Si quieres más, baja en la página para que se carguen y vuelve a pulsar «Todos».",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = Importador.importarVarios(ctx, lista)
                    confirmar = null
                    aviso = "$n vídeos añadidos a la cola."
                }) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } },
        )
    }
}

private const val INICIO = "https://www.tiktok.com/login"
/** Con la sesión iniciada, TikTok lleva de aquí al perfil propio (con las pestañas Vídeos y Favoritos). */
private const val PERFIL = "https://www.tiktok.com/profile"
private const val AGENTE_ESCRITORIO =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * En el WebView, la web de TikTok a veces calcula «100vh» como 0 y esconde todo menos la cabecera (pasaba en
 * la página de inicio de sesión del Redmi). Si es así, se fija la altura a la de la ventana.
 */
private const val JS_ALTO = """
(function(){
  var p = document.createElement('div');
  p.style.cssText = 'position:absolute;height:100vh;width:1px;visibility:hidden';
  document.body && document.body.appendChild(p);
  var cero = p.offsetHeight < 10;
  p.remove();
  var s = document.getElementById('chupchup-alto');
  if (cero && innerHeight > 0) {
    if (!s) { s = document.createElement('style'); s.id = 'chupchup-alto'; document.head.appendChild(s); }
    s.textContent = 'html,body{height:' + innerHeight + 'px !important;}';
  } else if (s && !cero) { s.remove(); }
})()
"""

/** Enlaces de vídeo de la página, sin repetir y en orden, como JSON. */
private const val JS_ENLACES = """
(function(){
  var vistos = {}, res = [];
  document.querySelectorAll('a[href*="/video/"]').forEach(function(a){
    var m = a.href.match(/^https:\/\/www\.tiktok\.com\/@[^\/?#]+\/video\/(\d+)/);
    if (m && !vistos[m[1]]) { vistos[m[1]] = 1; res.push(m[0]); }
  });
  return JSON.stringify(res);
})()
"""

/**
 * Pone una etiqueta encima de cada vídeo de la cuadrícula que ya está en Chup Chup (verde) o en la cola
 * (naranja), y la quita si deja de estarlo. %IMPORTADOS% y %COLA% son listas JSON de números de vídeo.
 */
private const val JS_MARCAR = """
(function(){
  var imp = {}, cola = {};
  %IMPORTADOS%.forEach(function(i){ imp[i] = 1; });
  %COLA%.forEach(function(i){ cola[i] = 1; });
  document.querySelectorAll('a[href*="/video/"]').forEach(function(a){
    var m = a.href.match(/\/video\/(\d+)/);
    if (!m) return;
    var tipo = imp[m[1]] ? 'imp' : (cola[m[1]] ? 'cola' : '');
    var et = a.querySelector(':scope > .chupchup');
    if (!tipo) { if (et) et.remove(); a.style.outline = ''; a.style.opacity = ''; return; }
    if (!et) {
      et = document.createElement('div');
      et.className = 'chupchup';
      et.style.cssText = 'position:absolute;top:6px;left:6px;z-index:9;padding:3px 8px;border-radius:10px;' +
        'font:bold 13px sans-serif;color:#fff;pointer-events:none;box-shadow:0 1px 3px rgba(0,0,0,.5)';
      if (getComputedStyle(a).position === 'static') a.style.position = 'relative';
      a.appendChild(et);
    }
    et.textContent = tipo === 'imp' ? '✔ En Chup Chup' : '⏳ En cola';
    et.style.background = tipo === 'imp' ? '#2E7D32' : '#F57C00';
    a.style.outline = '4px solid ' + (tipo === 'imp' ? '#2E7D32' : '#F57C00');
    a.style.outlineOffset = '-4px';
    a.style.opacity = tipo === 'imp' ? '0.75' : '';
  });
})()
"""

private val numeroVideo = Regex("tiktok\\.com/.*?/(?:video|photo)/(\\d+)")

/** El número de un vídeo de TikTok en un enlace largo, o null. */
private fun idVideo(url: String): String? = numeroVideo.find(url)?.groupValues?.get(1)
