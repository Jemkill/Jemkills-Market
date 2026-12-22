package com.atajosbotones.app.profundidad

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.R
import com.atajosbotones.app.datos.AccionMultimedia
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.ModoSonido
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.datos.TipoConexion
import kotlinx.coroutines.launch

/**
 * Los dos botones de abajo de la pantalla de bloqueo (como la linterna y la cámara de iOS): se mantienen pulsados
 * para usarlos. Cada uno puede ser una función del sistema, una app o un atajo de Catapult. Se guardan como texto
 * en las preferencias de [Profundidad] (`boton_0` izquierda, `boton_1` derecha):
 * - una clave de [funciones] (`linterna`, `camara`…), o `nada`;
 * - `app:<componente>`: abre la app (antes pide desbloquear);
 * - `atajo:<id>|<nombre>`: ejecuta el atajo con su motor (que ya pide desbloquear si abre algo).
 * Las funciones se ejecutan con los mismos pasos que los atajos ([Paso]), sin desbloquear.
 */
object Botones {
    class Funcion(val clave: String, val nombre: String, val icono: Int, val paso: Paso?)

    val funciones = listOf(
        Funcion("linterna", "Linterna", R.drawable.bloqueo_linterna, Paso.Linterna(Modo.ALTERNAR)),
        Funcion("camara", "Cámara", R.drawable.bloqueo_camara, null),
        Funcion("sonido", "Sonido → vibración → silencio", R.drawable.bloqueo_sonido, Paso.Sonido(ModoSonido.CICLO)),
        Funcion("nomolestar", "No molestar", R.drawable.bloqueo_nomolestar, Paso.NoMolestar(Modo.ALTERNAR)),
        Funcion("musica", "Reproducir / pausar la música", R.drawable.bloqueo_musica, Paso.Multimedia(AccionMultimedia.PLAY_PAUSA)),
        Funcion("rotacion", "Girar la pantalla sola", R.drawable.bloqueo_rotacion, Paso.Rotacion(Modo.ALTERNAR)),
        Funcion("wifi", "Wi‑Fi (con Shizuku)", R.drawable.bloqueo_wifi, Paso.Conexion(TipoConexion.WIFI, Modo.ALTERNAR)),
        Funcion("bluetooth", "Bluetooth (con Shizuku)", R.drawable.bloqueo_bluetooth, Paso.Conexion(TipoConexion.BLUETOOTH, Modo.ALTERNAR)),
        Funcion("datos", "Datos móviles (con Shizuku)", R.drawable.bloqueo_datos, Paso.Conexion(TipoConexion.DATOS, Modo.ALTERNAR)),
        Funcion("avion", "Modo avión (con Shizuku)", R.drawable.bloqueo_avion, Paso.Conexion(TipoConexion.AVION, Modo.ALTERNAR)),
    )

    const val NADA = "nada"
    private val PREDETERMINADOS = listOf("linterna", "camara")

    private fun sp(c: Context) = c.getSharedPreferences("profundidad", Context.MODE_PRIVATE)

    fun leer(c: Context, lado: Int): String = sp(c).getString("boton_$lado", PREDETERMINADOS[lado]) ?: NADA

    fun guardar(c: Context, lado: Int, accion: String) {
        sp(c).edit().putString("boton_$lado", accion).apply()
    }

    fun funcion(accion: String) = funciones.firstOrNull { it.clave == accion }

    private fun componente(accion: String) =
        accion.takeIf { it.startsWith("app:") }?.let { ComponentName.unflattenFromString(it.removePrefix("app:")) }

    fun nombre(c: Context, accion: String): String {
        funcion(accion)?.let { return it.nombre }
        componente(accion)?.let { cn ->
            return try {
                c.packageManager.getActivityInfo(cn, 0).loadLabel(c.packageManager).toString()
            } catch (_: Exception) {
                cn.packageName
            }
        }
        if (accion.startsWith("atajo:")) return "Atajo: " + accion.substringAfter("|", "?")
        return "Nada"
    }

    fun icono(c: Context, accion: String): Drawable? {
        funcion(accion)?.let { return ContextCompat.getDrawable(c, it.icono)?.mutate() }
        componente(accion)?.let { cn ->
            return try {
                c.packageManager.getActivityIcon(cn)
            } catch (_: Exception) {
                null
            }
        }
        if (accion.startsWith("atajo:")) return ContextCompat.getDrawable(c, R.drawable.ic_catapulta)?.mutate()
        return null
    }

    /** Si el icono es un dibujo de una sola tinta (se pinta del color del botón) o el de una app (tal cual). */
    fun esGlifo(accion: String) = funcion(accion) != null || accion.startsWith("atajo:")

    /**
     * Ejecuta [accion] desde la pantalla de bloqueo [a]. [desbloquear] pide la huella o el PIN y, hecho, llama a
     * lo que se le pase.
     */
    fun ejecutar(a: Activity, accion: String, desbloquear: (() -> Unit) -> Unit) {
        val app = a.application as AtajosApp
        if (accion == "camara") {
            // La cámara «segura» se abre encima del bloqueo, como en cualquier móvil.
            try {
                val i = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)
                Profundidad.alAbrirCamara(a.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName)
                a.startActivity(i)
            } catch (_: Exception) {
                desbloquear { a.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            return
        }
        funcion(accion)?.paso?.let { paso ->
            app.ejecutor.ejecutarRutina(Rutina(nombre = "Pantalla de bloqueo", pasos = listOf(paso)))
            return
        }
        componente(accion)?.let { cn ->
            desbloquear {
                try {
                    a.startActivity(
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                    )
                } catch (_: Exception) {
                    a.packageManager.getLaunchIntentForPackage(cn.packageName)?.let {
                        a.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            return
        }
        if (accion.startsWith("atajo:")) {
            val id = accion.removePrefix("atajo:").substringBefore("|").toLongOrNull() ?: return
            app.alcance.launch {
                val m = app.repo.obtener(id) ?: return@launch
                app.ejecutor.lanzar(m)
            }
        }
    }
}
