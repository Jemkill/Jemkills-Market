package com.catapult.campeones.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Tipo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalDatos = staticCompositionLocalOf<Datos> { error("Datos sin cargar") }

@Composable
fun TemaCampeones(contenido: @Composable () -> Unit) {
    val oscuro = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val esquema: ColorScheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
        if (oscuro) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else if (oscuro) darkColorScheme(primary = Color(0xFFFF8A80)) else lightColorScheme(primary = Color(0xFFC62828))
    MaterialTheme(colorScheme = esquema, content = contenido)
}

/** Imágenes de los Pokémon, leídas de assets/sprites y guardadas en memoria. */
object Sprites {
    private val cache = LruCache<String, ImageBitmap>(160)

    fun enCache(nombre: String) = cache.get(nombre)

    fun cargar(ctx: Context, nombre: String): ImageBitmap? = cache.get(nombre) ?: try {
        ctx.assets.open("sprites/$nombre.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            ?.also { cache.put(nombre, it) }
    } catch (_: Exception) {
        null
    }
}

@Composable
fun Sprite(nombre: String?, modifier: Modifier = Modifier, tam: Dp = 56.dp) {
    val ctx = LocalContext.current
    var img by remember(nombre) { mutableStateOf(nombre?.let { Sprites.enCache(it) }) }
    LaunchedEffect(nombre) {
        if (img == null && nombre != null) img = withContext(Dispatchers.IO) { Sprites.cargar(ctx, nombre) }
    }
    Box(modifier.size(tam), contentAlignment = Alignment.Center) {
        img?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
}

fun Modifier.clip50() = clip(RoundedCornerShape(50))
fun Modifier.fondo(c: Color) = background(c)
fun Modifier.borde(c: Color) = border(1.5.dp, c, RoundedCornerShape(50))

fun colorTipo(clave: String) = Color(Tipo.de(clave)?.color ?: 0xFF888888)
fun nombreTipo(clave: String) = Tipo.de(clave)?.nombre ?: clave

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

@Composable
fun FilaTipos(tipos: List<String>, pequeno: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { tipos.forEach { ChipTipo(it, pequeno = pequeno) } }
}

fun nombreCategoria(c: String) = when (c) {
    "physical" -> "Físico"
    "special" -> "Especial"
    else -> "Estado"
}

fun colorCategoria(c: String) = when (c) {
    "physical" -> Color(0xFFE5553B)
    "special" -> Color(0xFF4F6FD8)
    else -> Color(0xFF8C8C8C)
}

@Composable
fun ChipCategoria(c: String) {
    Text(
        nombreCategoria(c),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(colorCategoria(c).copy(alpha = .18f))
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = colorCategoria(c),
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Color de una barra de estadística según el valor base (como en casi todas las Pokédex). */
fun colorStat(v: Int, max: Int = 255): Color {
    val f = v.toFloat() / max * 255
    return when {
        f < 50 -> Color(0xFFF34444)
        f < 70 -> Color(0xFFFF7F0F)
        f < 90 -> Color(0xFFFFDD57)
        f < 110 -> Color(0xFFA0E515)
        f < 130 -> Color(0xFF23CD5E)
        else -> Color(0xFF00C2B8)
    }
}

@Composable
fun BarraStat(stat: Stat, valor: Int, max: Int = 200, extra: String? = null, colorTexto: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stat.corto, Modifier.width(40.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor.toString(), Modifier.width(40.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colorTexto)
        Box(
            Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth((valor.toFloat() / max).coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(50)).background(colorStat(valor, max * 255 / 200)),
            )
        }
        if (extra != null) Text(extra, Modifier.padding(start = 8.dp).width(64.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CampoBusqueda(texto: String, alCambiar: (String) -> Unit, pista: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = texto,
        onValueChange = alCambiar,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(pista) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            if (texto.isNotEmpty()) IconButton(onClick = { alCambiar("") }) { Icon(Icons.Rounded.Close, "Borrar") }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
    )
}

/** Diálogo a pantalla casi completa con buscador y una lista para elegir un elemento. */
@Composable
fun <T> DialogoLista(
    titulo: String,
    elementos: List<T>,
    texto: (T) -> String,
    alCerrar: () -> Unit,
    alElegir: (T) -> Unit,
    cabecera: (@Composable () -> Unit)? = null,
    fila: @Composable (T) -> Unit,
) {
    var busqueda by remember { mutableStateOf("") }
    Dialog(onDismissRequest = alCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(.94f).fillMaxHeight(.88f).imePadding(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(top = 16.dp)) {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(titulo, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = alCerrar) { Icon(Icons.Rounded.Close, "Cerrar") }
                }
                CampoBusqueda(busqueda, { busqueda = it }, "Buscar", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                cabecera?.invoke()
                val q = Datos.normalizar(busqueda)
                val filtrados = remember(busqueda, elementos) {
                    if (q.isEmpty()) elementos else elementos.filter { Datos.normalizar(texto(it)).contains(q) }
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(filtrados) { e ->
                        Box(Modifier.fillMaxWidth().clickable { alElegir(e) }.padding(horizontal = 20.dp, vertical = 10.dp)) { fila(e) }
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun Seccion(titulo: String, modifier: Modifier = Modifier, accion: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        accion?.invoke()
    }
}

@Composable
fun TextoSecundario(t: String, modifier: Modifier = Modifier, maxLineas: Int = Int.MAX_VALUE) {
    Text(
        t, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLineas, overflow = TextOverflow.Ellipsis,
    )
}
