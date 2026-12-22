package com.atajosbotones.app.logica

import android.app.Activity
import android.os.Build
import android.window.OnBackInvokedDispatcher

/**
 * Desde Android 16 (con targetSdk 36) el sistema ya no llama a `onBackPressed()`: cierra la actividad sin más. Esto lo
 * devuelve a como era: el gesto o el botón Atrás hacen lo que diga el `onBackPressed()` de la actividad.
 */
fun Activity.atrasComoSiempre() {
    if (Build.VERSION.SDK_INT < 33) return
    @Suppress("DEPRECATION")
    onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { onBackPressed() }
}
