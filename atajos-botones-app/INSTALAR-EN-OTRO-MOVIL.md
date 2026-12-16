# Catapult en otro móvil

Guía para pasar Catapult (con su pantalla de inicio) a otra persona. Los permisos no viajan de un móvil a otro:
Android obliga a darlos en cada uno. Pero con **Shizuku** Catapult se los da casi todos sola.

Funciona en cualquier Android 10 o más nuevo; lo propio de HyperOS (bloquear su panel, la isla, el LED) solo
en móviles Xiaomi con HyperOS.

**Dentro de la app** está la misma guía, con lo que ya está hecho marcado y un botón para cada paso:
Ajustes de la pantalla de inicio › **«Primeros pasos»** (se abre sola la primera vez si falta algo).

## 1. Instalar Catapult

1. Descargar el APK de la última release «Atajos de botones (build N)» del repositorio (archivo
   `atajos-botones-N.apk`) o pasarlo por WhatsApp, Drive…
2. Abrirlo e instalarlo (el móvil pedirá permitir «instalar apps desconocidas» a la app desde la que se abre).

## 2. Instalar y arrancar Shizuku (una vez, sin ordenador)

1. Instalar **Shizuku** desde Play Store.
2. Ajustes › Mi dispositivo › Todas las especificaciones › tocar 7 veces «Versión de HyperOS» (en otros móviles,
   «Número de compilación») para activar las opciones de desarrollador.
3. Ajustes › Ajustes adicionales › Opciones de desarrollador › activar **«Depuración inalámbrica»** (con wifi).
4. Abrir Shizuku › «Emparejar» (sigue sus pasos: código de emparejamiento en la notificación) y luego
   «Iniciar».
5. Poner Catapult como pantalla de inicio (pulsar el botón de inicio y elegir Catapult, o Ajustes › Apps ›
   Apps predeterminadas › Pantalla de inicio) y en ella: mantener pulsado un hueco › Ajustes › «Shizuku y
   permisos» › tocar **«Shizuku»** → **Permitir**.

Shizuku hay que volver a «Iniciar» **después de cada reinicio** del móvil (con la depuración inalámbrica y wifi).

## 3. Catapult se configura sola

Con Shizuku en marcha, Catapult revisa sus permisos al abrirse, al volver a la pantalla de inicio y cada
15 minutos, y se da lo que le falte: accesibilidad, acceso a las notificaciones, mandar notificaciones, «No
molestar», ajustes del sistema y protegidos, contactos y archivos (Buscador), sin restricciones de batería,
widgets y ser la pantalla de inicio. Se comprueba en Ajustes de la pantalla de inicio › «Permisos».

Si en algún momento no hay Shizuku, lo que falte se da a mano: Ajustes › Accesibilidad › Catapult, y
Ajustes › Notificaciones › Acceso a notificaciones › Catapult. Para que la accesibilidad se reactive sola
aunque se pare, `WRITE_SECURE_SETTINGS` (Catapult se lo da con Shizuku; sin Shizuku, por ADB, ver
`TRASPASO-ADB.md`).

## 4. Copiar la pantalla de inicio (opcional)

En el móvil de origen: Ajustes de la pantalla de inicio › «Copia de seguridad» › **Guardar copia** (un archivo
`.json`). En el nuevo: lo mismo › **Restaurar copia**. Pasa páginas, carpetas, dock, centro de control, gestos y
ajustes. No pasan: las apps que no estén instaladas, los widgets (hay que volver a ponerlos) ni los iconos
hechos con imágenes de la galería. Ojo: la copia lleva la distribución de apps de quien la hace.

## 5. Ajustes recomendados

- Ajustes de la pantalla de inicio › «Bloquear el panel de HyperOS» y «Paneles de Catapult en todas las apps»
  (de serie, encendidos).
- «Apagar la isla de HyperOS» si molesta la isla.
