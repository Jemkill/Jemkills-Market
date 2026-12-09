package com.catapult.dexteca.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Pagina
import com.catapult.dexteca.datos.Seccion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CampoBusqueda(texto: String, alCambiar: (String) -> Unit, pista: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = texto,
        onValueChange = alCambiar,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(pista, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            if (texto.isNotEmpty()) IconButton(onClick = { alCambiar("") }) { Icon(Icons.Rounded.Close, "Borrar") }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
fun ChipTipo(clave: String, modifier: Modifier = Modifier, pequeno: Boolean = false) {
    Text(
        nombreTipo(clave),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(colorTipo(clave))
            .padding(horizontal = if (pequeno) 6.dp else 10.dp, vertical = if (pequeno) 1.dp else 3.dp),
        color = Color.White,
        fontSize = if (pequeno) 10.sp else 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

/** Miniaturas ya leídas del disco, para no decodificarlas cada vez que aparecen en una lista. */
private object Miniaturas {
    private val cache = LruCache<String, ImageBitmap>(400)

    fun cargar(a: Almacen, url: String, lado: Int): ImageBitmap? {
        cache.get(url)?.let { return it }
        val f = a.archivoImagen(url)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var escala = 1
        while (o.outWidth / (escala * 2) >= lado && o.outHeight / (escala * 2) >= lado) escala *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = escala }) ?: return null
        return b.asImageBitmap().also { cache.put(url, it) }
    }
}

/** Imagen ya descargada (si todavía no está, un hueco del mismo tamaño). */
@Composable
fun ImagenLocal(url: String?, tamano: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val a = remember { Almacen.de(ctx) }
    val v by a.version.collectAsState()
    val imagen by produceState<ImageBitmap?>(null, url, v) {
        if (url != null && value == null) value = withContext(Dispatchers.IO) { Miniaturas.cargar(a, url, 192) }
    }
    Box(modifier.size(tamano), contentAlignment = Alignment.Center) {
        imagen?.let { Image(it, null, Modifier.size(tamano), contentScale = ContentScale.Fit) }
    }
}

/** Lista de páginas de una sección, que se vuelve a leer cuando la descarga avanza. */
@Composable
fun paginasDe(s: Seccion): List<Pagina>? {
    val ctx = LocalContext.current
    val a = remember { Almacen.de(ctx) }
    val v by a.version.collectAsState()
    var lista by remember(s) { mutableStateOf<List<Pagina>?>(null) }
    LaunchedEffect(s, v) { lista = withContext(Dispatchers.IO) { a.paginas(s) } }
    return lista
}

/** Fila de una página en una lista: imagen (si tiene), título y datos. */
@Composable
fun FilaPagina(p: Pagina, alPulsar: () -> Unit, titulo: String = p.titulo, extra: @Composable () -> Unit = {}) {
    Tarjeta(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        alPulsar = alPulsar,
        relleno = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.miniatura != null) {
                ImagenLocal(p.miniatura, 36.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(titulo, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    p.tipos.forEach { ChipTipo(it, pequeno = true) }
                    extra()
                    if (p.generacion > 0) {
                        Text("Gen. ${p.generacion}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (!p.descargada) {
                Icon(Icons.Rounded.CloudOff, "Sin descargar", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

/** Píldoras de un filtro en una fila que se desplaza de lado. */
@Composable
fun FilaPildoras(contenido: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) { contenido() }
}
