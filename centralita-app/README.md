# Centralita PC – contestar llamadas del móvil Android desde Windows

Dos piezas:
- **android/** – app del móvil (Kotlin, sin librerías externas). Escucha en el puerto 8765.
- **pc/** – app de Windows (Python, sin librerías externas).

Se compila en GitHub Actions (workflow `centralita-apk.yml`) al subir cambios de esta carpeta a `main`: la release
«Centralita (build N)» trae `centralita-N.apk` (paquete `com.example.centralitabridge`) y `CentralitaPC.exe`.

## 1. Instalar la app en el móvil
1. Descarga `centralita-N.apk` de la última release «Centralita» e instálalo
   (o, con el móvil por cable, `adb install -r centralita-N.apk`).
2. En la app pulsa, por orden: **Conceder permisos**, **Quitar optimización de batería** e **Iniciar servicio**.
3. Anota la **IP** y el **token** que aparecen en pantalla.

En Xiaomi, Huawei u Oppo activa también el *inicio automático* de la app. En Samsung, pon la batería de la app en *Sin restricciones*.

## 2. App del PC
1. Descarga `CentralitaPC.exe` de la misma release y ábrelo. (O, con Python 3.9 o superior, doble clic en
   `pc/iniciar.bat`.)
2. Elige **WiFi**, escribe la IP y el token, y pulsa **Conectar**.

**Modo USB (latencia mínima):** instala *Android SDK Platform-Tools*, deja el móvil conectado por cable con depuración USB y elige **USB (adb)**. No hace falta la IP.

## 3. El audio
Android no deja a las apps capturar el audio de una llamada, así que la voz va por Bluetooth:
- **Opción A – el PC como manos libres:** empareja el móvil con *Enlace Móvil* de Windows y activa las llamadas allí. Cuando contestes desde Centralita PC, oirás y hablarás por el PC.
- **Opción B – auriculares Bluetooth emparejados con el móvil:** es lo más simple y sin retraso.

## Uso
- Al entrar una llamada suena un **tono propio** y la **voz de Windows dice quién llama** (nombre del contacto o
  número), por la salida de sonido predeterminada del PC: si son los cascos, lo oyes en los cascos. Se activan o
  quitan con «Tono de llamada» y «Decir quién llama», y «Probar» los hace sonar.
- El botón ⚙ enseña u oculta los datos de conexión.
- En el móvil no hace falta tener la app abierta: basta con que el servicio esté **Activo**. Con «Arrancar al
  encender el móvil» (activado de serie) vuelve a arrancar solo al reiniciar y al actualizar la app.
- **Ctrl+Alt+A** contesta y **Ctrl+Alt+H** cuelga o rechaza, aunque la ventana esté minimizada.
- Al entrar una llamada, la ventana salta al frente y suena un aviso.
- Puedes llamar escribiendo el número, y hacer doble clic en el historial para rellamar.
- El historial se guarda solo en memoria y se borra al cerrar.

## Seguridad
- Solo se aceptan órdenes con el token correcto. Si lo cambias en el móvil, cámbialo también en el PC.
- Usa la app solo en la red de la oficina o por USB. **No abras el puerto 8765 a Internet.**
- `config.json` guarda la IP y el token en el PC.

## Limitaciones conocidas
- Usa las APIs de Android `acceptRingingCall` y `endCall`. Siguen funcionando, pero algún fabricante podría bloquearlas.
- Si el móvil cambia de IP, asígnale una IP fija en el router o usa el modo USB.
