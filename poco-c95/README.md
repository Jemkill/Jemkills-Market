# POCO C95 Pro: pasar del Redmi y quitar el bloatware (lo hace Claude)

Objetivo: estrenar el POCO con los datos del Redmi y lo más limpio posible. La limpieza la hace **Claude Code
desde el otro PC por ADB**; tú solo haces lo que exige tocar el móvil.

Todo se quita con `pm uninstall --user 0`: sin root, sin perder garantía, sin borrar nada del sistema y se
puede deshacer (`restaurar.ps1`). Un restablecimiento de fábrica lo devuelve todo.

| Archivo | Qué es |
|---|---|
| `limpiar.ps1` | Comprueba el móvil, guarda la lista de apps, quita el bloatware y lo apunta |
| `bloatware.txt` | Lista de lo que se quita (las líneas con `#` no se tocan). Game Center se conserva; Notas se quita (se usa Keep) |
| `restaurar.ps1` | Recupera una app quitada, o todas |
| `registro/` | Lo crea el script: listas de apps de antes y `desinstaladas.txt` |

---

## Lo que haces tú

### Fase 0. En el Redmi, antes de nada

1. **Doble factor** (Google Authenticator, Microsoft Authenticator…): prepara la exportación. En Google
   Authenticator: menú › «Transferir cuentas» › «Exportar cuentas». Es lo más importante.
2. **WhatsApp**: actualízalo y haz copia (Ajustes › Chats › Copia de seguridad) por si acaso.
3. **Google Fotos**: comprueba que la copia está al día.
4. Ten a mano el DNI o las claves del **banco** (pedirá registrar el móvil nuevo).
5. Carga los dos móviles y ten un cable **USB-C a USB-C**.

### Fase 1. Encender el POCO y copiar el Redmi

1. Idioma (Español) y región (España). Conéctate al Wi-Fi.
2. En «Copiar apps y datos» elige **«Desde un dispositivo Android»**, une los dos móviles con el cable,
   acepta en el Redmi e inicia sesión en Google cuando lo pida.
3. Elige qué copiar (apps, fotos, mensajes, contactos, ajustes, WhatsApp) y espera.
4. Pantalla de **apps recomendadas** (de Xiaomi o Google): **desmárcalas todas**.
5. Cuenta Xiaomi: omitir. Desactiva lo opcional: anuncios personalizados, datos de uso, diagnóstico…
6. Termina hasta la pantalla de inicio.

### Fase 2. Activar la depuración USB

1. Ajustes › Sobre el teléfono › pulsa **7 veces** en «Versión de HyperOS».
2. Ajustes › Ajustes adicionales › Opciones de desarrollador › **Depuración USB** (la de «ajustes de
   seguridad» no hace falta).

### Fase 3. Dejárselo a Claude

1. En el otro PC: abre la carpeta del repositorio, haz `git pull` y abre Claude Code en ella.
2. Conecta el POCO al PC con un cable **de datos**. Si pregunta el modo USB: «Transferencia de archivos».
3. Pega esto:

```text
Lee poco-c95/README.md. Tengo el POCO conectado por cable con la depuración USB activada:
hazlo tú todo y pregúntame lo que haga falta.
```

4. Cuando salga en el móvil «¿Permitir depuración USB?», marca **«Permitir siempre desde este ordenador»**.
5. Contesta a lo que te pregunte. Al final te pedirá reiniciar el móvil y comprobar que todo va bien.

### Después

- Importa el doble factor en el POCO (Google Authenticator › «Importar cuentas» › escanea el QR del Redmi)
  y prueba un código. Comprueba WhatsApp y el banco.
- **No borres el Redmi** hasta que todo eso funcione en el POCO.
- Al cabo de un día, repite la fase 3 («vuelve a limpiar el POCO»): Play Store a veces instala apps por su
  cuenta tras iniciar sesión.

---

## Instrucciones para Claude (sesión del otro PC)

El usuario quiere que **lo hagas tú todo**: no le pidas que ejecute comandos. Usa la herramienta de
PowerShell desde la raíz del repositorio. `limpiar.ps1` sin `-SinPreguntas` usa `Read-Host`, que no
puedes contestar: **lánzalo siempre con `-SinPreguntas`**, y las decisiones pregúntalas en el chat con
preguntas de opción múltiple (AskUserQuestion), por grupos de hasta 4 apps.

1. **Preparación.** `git pull`. Comprueba que existe `poco-c95\platform-tools\adb.exe` o `adb` en el PATH;
   si no, `limpiar.ps1 -SinPreguntas -Simular` lo descarga de dl.google.com (avísale antes de que vas a
   descargar las Platform-Tools oficiales de Google).
2. **Conexión.** `adb devices`. Si sale `unauthorized`, pídele que acepte el aviso en el móvil marcando
   «Permitir siempre». Si no sale nada: cable de datos, depuración USB activada, modo «Transferencia de
   archivos». Si el script acaba con `ESTADO: SIN_MOVIL` (código 2), es esto mismo.
3. **Inventario.** Lanza:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1 -SinPreguntas -Simular
   ```
   Guarda las listas en `poco-c95\registro\` y enseña qué quitaría. Lee `apps-sistema-*.txt` y
   `apps-terceros-*.txt`.
4. **Lista de bloatware.** Resume al usuario lo que se va a quitar de `bloatware.txt` (agrupado: Xiaomi,
   Google, socios). Busca en `apps-sistema-*.txt` bloatware que **no** esté en la lista (Xiaomi, Google o
   socios, no protegido): explica qué es cada uno y pregunta. Lo que acepte, añádelo a `bloatware.txt`; lo
   que quiera conservar de la lista, coméntalo con `#`. Decisiones ya tomadas: Game Center se conserva,
   Notas se quita (usa Keep). En este móvil va la build personalizada **Catapult POCO**
   (`com.atajosbotones.app.poco`: solo Atajos, Rutinas, Iconos y Escudo), no la Catapult completa.
5. **Apps de terceros.** En `apps-terceros-*.txt` están **mezcladas las de fábrica y las que el usuario
   copió del Redmi**. Clasifícalas: de fábrica claras (Facebook, Amazon, Netflix, juegos de relleno tipo
   `com.block.*`, apps de la tienda…), suyas probables, y dudosas. Pregunta por las de fábrica y las dudosas;
   no propongas quitar las que parezcan suyas. En la duda, se deja.
6. **Nunca** propongas nada que coincida con `$protegidos` de `limpiar.ps1` (el script además lo impide).
   Si no sabes qué hace un paquete, dilo y recomienda dejarlo.
7. **Confirmación final.** Enséñale la lista completa de lo que vas a quitar y espera un sí. Después:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1 -SinPreguntas -Terceros "paquete1,paquete2"
   ```
   (sin `-Terceros` no se quita ninguna app de terceros). Revisa que todas salen `OK`; si alguna da
   `FALLO`, explícale qué significa (tabla de abajo).
8. **Comprobación.** Pídele que reinicie el móvil (o hazlo con `adb reboot` avisándole antes) y que
   compruebe llamadas, datos, cámara, pantalla de inicio, teclado y notificaciones. Si algo falla, recupera
   con `restaurar.ps1` lo último quitado que pueda estar relacionado.
9. **Anuncios.** Recuérdale lo que no se puede hacer por ADB: Ajustes › Contraseñas y seguridad ›
   Privacidad › Servicios de anuncios › desactivar recomendaciones personalizadas, y en cada app de Xiaomi
   que quede (Seguridad, Archivos, Temas, Galería…) desactivar «Recibir recomendaciones».
10. **Guardar.** Commit de `poco-c95/bloatware.txt` (si cambió) y `poco-c95/registro/`, y push a `main`
    (esta carpeta no lanza ningún workflow).

Si vuelve otro día a «limpiar otra vez»: repite desde el paso 3; el script solo quita lo que siga instalado.

---

## Referencia (por si hay que hacerlo a mano)

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1 -Simular
```

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1
```

Sin `-SinPreguntas` el script pregunta por teclado: S para la lista de bloatware y, en las apps de
terceros, **E** (una a una) o N, **no T**, porque ahí salen también las copiadas del Redmi.

Recuperar:

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 com.miui.notes
```

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 -Todas
```

Las apps de terceros que se quitaron del todo se reinstalan desde Play Store.

| Mensaje | Qué pasa |
|---|---|
| `unauthorized` | No se ha aceptado el aviso de la huella en el móvil |
| No aparece el móvil / `ESTADO: SIN_MOVIL` | Cable solo de carga, o falta activar «Depuración USB» |
| `Failure [DELETE_FAILED_INTERNAL_ERROR]` | Esa app no se deja quitar así: déjala |
| `Failure [not installed for 0]` | Ya estaba quitada |
| `IGNORADA` | El paquete pasado en `-Terceros` no es de terceros, no está o está protegido |

El script nunca toca: pantalla de inicio, Play Store, servicios de Google, Seguridad, instalador de
paquetes, teclado, ajustes, teléfono, Temas, cuenta Xiaomi, Buscar dispositivo, ni las apps del
repositorio (`com.catapult.*` y `com.atajosbotones.*`).
