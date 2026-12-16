# Copia Tesela (widgets-app) dentro de Catapult, con los recursos prefijados «tesela_».
# Uso, desde la raíz del repositorio: python atajos-botones-app/scripts/portar-tesela.py . <carpeta temporal>
# Ojo: borra y rehace atajos-botones-app/.../tesela/ (el código) y deja en la carpeta temporal los componentes
# del manifiesto para pegarlos a mano. Los cambios hechos a mano dentro de tesela/ se perderían.
import io, os, re, shutil, sys
raiz = sys.argv[1]
ORI = os.path.join(raiz, 'widgets-app/app/src/main')
DES = os.path.join(raiz, 'atajos-botones-app/app/src/main')
PKG_O, PKG_D = 'com.tesela.widgets', 'com.atajosbotones.app.tesela'

def leer(p): return io.open(p, encoding='utf-8').read()
def escribir(p, s):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    io.open(p, 'w', encoding='utf-8', newline='\n').write(s)

nombres = {}
for tipo in ('drawable', 'layout', 'xml'):
    nombres[tipo] = set(os.path.splitext(f)[0] for f in os.listdir(os.path.join(ORI, 'res', tipo)))
nombres['drawable'].discard('ic_launcher_foreground')
strings = re.findall(r'<string name="([^"]+)"', leer(os.path.join(ORI, 'res/values/strings.xml')))
nombres['string'] = set(strings) - {'app_name'}
nombres['color'] = set(re.findall(r'<color name="([^"]+)"', leer(os.path.join(ORI, 'res/values/colors.xml'))))
ESTILOS = [('Theme.Tesela', 'Tema.Tesela'), ('TextoWidget', 'TeselaTexto')]

def cambiar_xml(s):
    for tipo, ns in nombres.items():
        s = re.sub(r'@%s/([A-Za-z0-9_]+)' % tipo, lambda m: '@%s/tesela_%s' % (tipo, m.group(1)) if m.group(1) in ns else m.group(0), s)
    for a, b in ESTILOS:
        s = re.sub(r'(@style/|name="|parent=")' + re.escape(a) + r'\b', lambda m: m.group(1) + b, s)
    return s.replace(PKG_O, PKG_D)

def cambiar_kt(s):
    for tipo, ns in nombres.items():
        s = re.sub(r'\bR\.%s\.([A-Za-z0-9_]+)' % tipo, lambda m: 'R.%s.tesela_%s' % (tipo, m.group(1)) if m.group(1) in ns else m.group(0), s)
    s = s.replace('import com.tesela.widgets.R\n', 'import com.atajosbotones.app.R\n')
    s = s.replace('import com.tesela.widgets.BuildConfig\n', 'import com.atajosbotones.app.BuildConfig\n')
    s = s.replace('import com.tesela.widgets.app\n', 'import com.atajosbotones.app.tesela.Tesela\n')
    s = re.sub(r'\b[A-Za-z_][A-Za-z0-9_@]*\.app\.alcance\b', 'Tesela.alcance', s)
    s = s.replace('getSharedPreferences("tiempo"', 'getSharedPreferences("tesela_tiempo"')
    s = s.replace('ARCHIVO = "paletas"', 'ARCHIVO = "tesela_paletas"')
    return s.replace(PKG_O, PKG_D)

# Código (menos TeselaApp, que se cambia por Tesela.kt)
jo = os.path.join(ORI, 'java/com/tesela/widgets'); jd = os.path.join(DES, 'java/com/atajosbotones/app/tesela')
if os.path.exists(jd): shutil.rmtree(jd)
for d, _, fs in os.walk(jo):
    for f in fs:
        if f == 'TeselaApp.kt': continue
        o = os.path.join(d, f)
        escribir(os.path.join(jd, os.path.relpath(o, jo)), cambiar_kt(leer(o)))
escribir(os.path.join(jd, 'Tesela.kt'), '''package com.atajosbotones.app.tesela

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Tesela (antes la app aparte `widgets-app/`, `com.tesela.widgets`) dentro de Catapult: widgets de calendario
 * y reloj con el tiempo. El código es el de Tesela copiado con `scripts/portar-tesela.py` (paquete
 * `com.atajosbotones.app.tesela`, recursos con el prefijo `tesela_`).
 */
object Tesela {
    /** Los fallos en tareas de fondo se registran y no cierran la app. */
    private val manejador = CoroutineExceptionHandler { _, e -> Log.w("Tesela", "Fallo en segundo plano", e) }

    /** Ámbito que sobrevive a pantallas y receptores (actualizar widgets tras cerrar una actividad, etc.). */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default + manejador)
}

/** En Tesela guardaba el último cierre; dentro de Catapult eso lo hace su propio registro de errores. */
object RegistroErrores {
    private fun archivo(contexto: Context) = File(contexto.filesDir, "tesela_ultimo_error.txt")

    fun leer(contexto: Context): String? = archivo(contexto).takeIf { it.exists() }?.readText()

    fun borrar(contexto: Context) {
        archivo(contexto).delete()
    }
}
''')

# Recursos
for tipo in ('drawable', 'layout', 'xml'):
    for f in os.listdir(os.path.join(ORI, 'res', tipo)):
        n = os.path.splitext(f)[0]
        if n not in nombres[tipo]: continue
        escribir(os.path.join(DES, 'res', tipo, 'tesela_' + f), cambiar_xml(leer(os.path.join(ORI, 'res', tipo, f))))
def valores(rel, destino):
    s = leer(os.path.join(ORI, 'res', rel))
    s = re.sub(r'\s*<string name="app_name">[^<]*</string>', '', s)
    s = re.sub(r'<(string|color) name="([^"]+)"', lambda m: '<%s name="tesela_%s"' % (m.group(1), m.group(2)), s)
    escribir(os.path.join(DES, 'res', destino), cambiar_xml(s))
valores('values/strings.xml', 'values/tesela_strings.xml')
valores('values/colors.xml', 'values/tesela_colors.xml')
valores('values/themes.xml', 'values/tesela_themes.xml')
valores('values-night/themes.xml', 'values-night/tesela_themes.xml')

# Manifiesto: los componentes de Tesela, para pegarlos en el de Catapult
m = leer(os.path.join(ORI, 'AndroidManifest.xml'))
cuerpo = m[m.index('<application'):m.index('</application>')]
cuerpo = cuerpo[cuerpo.index('>') + 1:]
cuerpo = cambiar_xml(cuerpo).replace('android:name=".', 'android:name=".tesela.')
escribir(os.path.join(sys.argv[2], 'componentes.xml'), cuerpo)
print('ok', {k: len(v) for k, v in nombres.items()})
