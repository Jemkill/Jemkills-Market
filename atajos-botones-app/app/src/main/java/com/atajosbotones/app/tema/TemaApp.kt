package com.atajosbotones.app.tema

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ModoTema(val etiqueta: String) { SISTEMA("Sistema"), CLARO("Claro"), OSCURO("Oscuro") }

/** Aspecto de Catapult (pantallas con Compose: todo menos Escudo y el Buscador). */
data class AjustesTema(
    val modo: ModoTema = ModoTema.SISTEMA,
    /** true = colores del fondo de pantalla (Material You, como hasta ahora); false = [color]. */
    val dinamico: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    /** Color principal propio. Por defecto, el naranja del icono. */
    val color: Int = NARANJA_CATAPULT,
    /** En modo oscuro, fondo negro puro (ahorra batería en pantallas OLED). */
    val negroPuro: Boolean = false,
)

const val NARANJA_CATAPULT = 0xFFF57C00.toInt()

/** Colores principales sugeridos para la app. */
val COLORES_APP: List<Int> = listOf(
    0xFFF57C00, 0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF5E35B1, 0xFF3949AB,
    0xFF1E88E5, 0xFF00897B, 0xFF43A047, 0xFFC0CA33, 0xFF6D4C41, 0xFF546E7A,
).map { c(it) }

object TemaApp {
    private const val ARCHIVO = "tema_app"
    private val _ajustes = MutableStateFlow<AjustesTema?>(null)

    fun ajustes(contexto: Context): StateFlow<AjustesTema?> {
        if (_ajustes.value == null) _ajustes.value = leer(contexto)
        return _ajustes
    }

    private fun prefs(contexto: Context) = contexto.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    private fun leer(contexto: Context): AjustesTema {
        val p = prefs(contexto)
        return AjustesTema(
            modo = ModoTema.entries.firstOrNull { it.name == p.getString("modo", null) } ?: ModoTema.SISTEMA,
            dinamico = p.getBoolean("dinamico", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
            color = p.getInt("color", NARANJA_CATAPULT),
            negroPuro = p.getBoolean("negro_puro", false),
        )
    }

    fun guardar(contexto: Context, a: AjustesTema) {
        prefs(contexto).edit {
            putString("modo", a.modo.name)
            putBoolean("dinamico", a.dinamico)
            putInt("color", a.color)
            putBoolean("negro_puro", a.negroPuro)
        }
        _ajustes.value = a
    }

    fun esquema(contexto: Context, a: AjustesTema, sistemaOscuro: Boolean): ColorScheme {
        val oscuro = when (a.modo) {
            ModoTema.SISTEMA -> sistemaOscuro
            ModoTema.CLARO -> false
            ModoTema.OSCURO -> true
        }
        val base = if (a.dinamico && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
        } else {
            desdeColor(a.color, oscuro)
        }
        return if (oscuro && a.negroPuro) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0A),
                surfaceContainer = Color(0xFF111111),
                surfaceContainerHigh = Color(0xFF161616),
                surfaceContainerHighest = Color(0xFF1C1C1C),
            )
        } else {
            base
        }
    }

    /** Esquema completo a partir de un solo color (fondos y tarjetas ligeramente teñidos de él). */
    private fun desdeColor(semilla: Int, oscuro: Boolean): ColorScheme {
        val s = opaco(semilla)
        fun mezcla(a: Int, b: Int, f: Float) = Color(ColorUtils.blendARGB(a, b, f))
        fun sobre(fondo: Int) = if (ColorUtils.calculateLuminance(fondo) > 0.45) Color(0xFF1C1B1F) else Color.White
        // Segundo y tercer color: el mismo tono más apagado y uno desplazado 60°.
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(s, it) }
        val secundario = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1] * 0.45f, hsv[2]))
        val terciario = android.graphics.Color.HSVToColor(floatArrayOf((hsv[0] + 60f) % 360f, hsv[1], hsv[2]))
        val blanco = 0xFFFFFFFF.toInt()
        val negro = 0xFF000000.toInt()
        return if (!oscuro) {
            // En claro, el principal no puede ser demasiado claro (texto blanco encima).
            val principal = if (ColorUtils.calculateLuminance(s) > 0.5) ColorUtils.blendARGB(s, negro, 0.35f) else s
            val fondo = ColorUtils.blendARGB(blanco, s, 0.03f)
            lightColorScheme(
                primary = Color(principal),
                onPrimary = sobre(principal),
                primaryContainer = mezcla(s, blanco, 0.78f),
                onPrimaryContainer = mezcla(s, negro, 0.6f),
                secondary = Color(ColorUtils.blendARGB(secundario, negro, 0.3f)),
                secondaryContainer = mezcla(secundario, blanco, 0.75f),
                onSecondaryContainer = mezcla(secundario, negro, 0.65f),
                tertiary = Color(ColorUtils.blendARGB(terciario, negro, 0.3f)),
                tertiaryContainer = mezcla(terciario, blanco, 0.78f),
                background = Color(fondo),
                surface = Color(fondo),
                surfaceVariant = mezcla(blanco, s, 0.10f),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = mezcla(blanco, s, 0.04f),
                surfaceContainer = mezcla(blanco, s, 0.06f),
                surfaceContainerHigh = mezcla(blanco, s, 0.08f),
                surfaceContainerHighest = mezcla(blanco, s, 0.11f),
                outlineVariant = mezcla(blanco, s, 0.22f),
            )
        } else {
            val principal = if (ColorUtils.calculateLuminance(s) < 0.25) ColorUtils.blendARGB(s, blanco, 0.4f) else s
            val fondo = ColorUtils.blendARGB(0xFF121212.toInt(), s, 0.04f)
            darkColorScheme(
                primary = Color(principal),
                onPrimary = sobre(principal),
                primaryContainer = mezcla(s, negro, 0.55f),
                onPrimaryContainer = mezcla(s, blanco, 0.75f),
                secondary = Color(ColorUtils.blendARGB(secundario, blanco, 0.35f)),
                secondaryContainer = mezcla(secundario, negro, 0.6f),
                onSecondaryContainer = mezcla(secundario, blanco, 0.8f),
                tertiary = Color(ColorUtils.blendARGB(terciario, blanco, 0.3f)),
                tertiaryContainer = mezcla(terciario, negro, 0.55f),
                background = Color(fondo),
                surface = Color(fondo),
                surfaceVariant = mezcla(0xFF121212.toInt(), s, 0.14f),
                surfaceContainerLowest = Color(0xFF0E0E0E),
                surfaceContainerLow = mezcla(0xFF161616.toInt(), s, 0.05f),
                surfaceContainer = mezcla(0xFF1A1A1A.toInt(), s, 0.07f),
                surfaceContainerHigh = mezcla(0xFF202020.toInt(), s, 0.08f),
                surfaceContainerHighest = mezcla(0xFF262626.toInt(), s, 0.10f),
                outlineVariant = mezcla(0xFF2E2E2E.toInt(), s, 0.15f),
            )
        }
    }
}

/** Tarjeta «Apariencia» de Ajustes. */
@Composable
fun TarjetaApariencia(contexto: Context, a: AjustesTema) {
    Tarjeta("Apariencia") {
        Text("Modo")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModoTema.entries.forEach { m ->
                if (m == a.modo) Button(onClick = {}) { Text(m.etiqueta) }
                else OutlinedButton(onClick = { TemaApp.guardar(contexto, a.copy(modo = m)) }) { Text(m.etiqueta) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Colores del fondo de pantalla", Modifier.weight(1f))
                Switch(checked = a.dinamico, onCheckedChange = { TemaApp.guardar(contexto, a.copy(dinamico = it)) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Negro puro en modo oscuro", Modifier.weight(1f))
            Switch(checked = a.negroPuro, onCheckedChange = { TemaApp.guardar(contexto, a.copy(negroPuro = it)) })
        }
        if (!a.dinamico) {
            Text("Color principal")
            SelectorColor(a.color, sugeridos = COLORES_APP) { TemaApp.guardar(contexto, a.copy(color = opaco(it))) }
        } else {
            TextoSecundario("Con los colores del fondo de pantalla, el color principal lo elige Android.")
        }
        TextoSecundario("Escudo y el Buscador tienen sus propias pantallas y no cambian.")
        if (a != AjustesTema()) {
            OutlinedButton(onClick = { TemaApp.guardar(contexto, AjustesTema()) }) { Text("Volver al tema de Catapult") }
        }
    }
}
