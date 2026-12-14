"""Saca los datos de Pokémon Champions de championslab.xyz y los deja en la app Campeones.

Uso (desde la raíz del repositorio):
    pip install pillow
    python champions-app/scripts/extraer_datos.py                 # datos + imágenes que falten
    python champions-app/scripts/extraer_datos.py --sprites       # además vuelve a bajar todas las imágenes
    python champions-app/scripts/extraer_datos.py --web https://otra-direccion.xyz   # si la web se muda

También se puede lanzar sin el PC: GitHub › Actions › «Campeones – actualizar datos» › Run workflow.

La web es una app de Next.js que lleva todos los datos metidos en sus archivos JavaScript. Este script
descarga esos archivos y busca dentro los objetos que interesan por su FORMA (no por nombres de Pokémon ni de
objetos concretos, que cambian de una regulación a otra, ni por nombres de archivo, que cambian en cada
despliegue). Escribe:
  - app/src/main/assets/datos.json      Pokémon, movimientos, objetos, sets, traducciones y la regulación
  - app/src/main/assets/sprites/*.webp  imágenes (se borran las que ya no se usan)
y muestra un resumen de lo que ha cambiado respecto a la versión anterior (también en el resumen de
GitHub Actions si se ejecuta allí). Si falta algo imprescindible se para SIN escribir nada.
"""

import io
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import date

WEB = "https://championslab.xyz"
for _i, _a in enumerate(sys.argv):
    if _a == "--web" and _i + 1 < len(sys.argv) and sys.argv[_i + 1].strip():
        WEB = sys.argv[_i + 1].strip().rstrip("/")
        if not WEB.startswith("http"):
            WEB = "https://" + WEB
CARPETA_APP = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets"))
CABECERAS = {"User-Agent": "Mozilla/5.0 (datos para uso personal)"}


class Fallo(Exception):
    """La web ha cambiado y no se encuentra algo imprescindible."""


def descargar(url, binario=False):
    for intento in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=CABECERAS), timeout=60) as r:
                datos = r.read()
                return datos if binario else datos.decode("utf-8")
        except urllib.error.HTTPError as e:
            if e.code == 404 or intento == 3:
                raise
            time.sleep(2)
        except Exception:  # noqa: BLE001
            if intento == 3:
                raise
            time.sleep(2)


# ---------------------------------------------------------------- lector de literales de JavaScript

class Lector:
    """Convierte un literal de objeto/array de JavaScript minificado en un valor de Python."""

    IDENT = re.compile(r"[A-Za-z_$][\w$]*")
    NUM = re.compile(r"-?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?")

    def __init__(self, texto, pos):
        self.t = texto
        self.i = pos

    def esp(self):
        while self.t[self.i] in " \n\r\t":
            self.i += 1

    def valor(self):
        self.esp()
        c = self.t[self.i]
        if c == "{":
            return self.objeto()
        if c == "[":
            return self.lista()
        if c in "\"'`":
            return self.cadena()
        if self.t.startswith("!0", self.i):
            self.i += 2
            return True
        if self.t.startswith("!1", self.i):
            self.i += 2
            return False
        if self.t.startswith("void 0", self.i):
            self.i += 6
            return None
        for palabra, v in (("null", None), ("true", True), ("false", False), ("undefined", None)):
            if self.t.startswith(palabra, self.i) and not re.match(r"[\w$]", self.t[self.i + len(palabra)]):
                self.i += len(palabra)
                return v
        if self.t.startswith("JSON.parse(", self.i):
            self.i += len("JSON.parse(")
            s = self.cadena()
            self.esp()
            assert self.t[self.i] == ")"
            self.i += 1
            return json.loads(s)
        m = self.NUM.match(self.t, self.i)
        if m:
            self.i = m.end()
            n = m.group()
            return float(n) if any(x in n for x in ".eE") else int(n)
        raise ValueError(f"valor no reconocido en {self.i}: {self.t[self.i:self.i + 60]!r}")

    def cadena(self):
        q = self.t[self.i]
        self.i += 1
        partes = []
        while True:
            c = self.t[self.i]
            if c == q:
                self.i += 1
                return "".join(partes)
            if c == "\\":
                n = self.t[self.i + 1]
                if n == "u":
                    if self.t[self.i + 2] == "{":
                        fin = self.t.index("}", self.i)
                        partes.append(chr(int(self.t[self.i + 3:fin], 16)))
                        self.i = fin + 1
                    else:
                        partes.append(chr(int(self.t[self.i + 2:self.i + 6], 16)))
                        self.i += 6
                    continue
                if n == "x":
                    partes.append(chr(int(self.t[self.i + 2:self.i + 4], 16)))
                    self.i += 4
                    continue
                partes.append({"n": "\n", "t": "\t", "r": "\r", "b": "\b", "f": "\f", "v": "\v", "0": "\0"}.get(n, n))
                self.i += 2
                continue
            partes.append(c)
            self.i += 1

    def clave(self):
        self.esp()
        c = self.t[self.i]
        if c in "\"'":
            return self.cadena()
        m = self.NUM.match(self.t, self.i)
        if m and not self.IDENT.match(self.t, self.i):
            self.i = m.end()
            return m.group()
        m = self.IDENT.match(self.t, self.i)
        if not m:
            raise ValueError(f"clave no reconocida en {self.i}: {self.t[self.i:self.i + 60]!r}")
        self.i = m.end()
        return m.group()

    def objeto(self):
        self.i += 1
        r = {}
        while True:
            self.esp()
            if self.t[self.i] == "}":
                self.i += 1
                return r
            k = self.clave()
            self.esp()
            assert self.t[self.i] == ":", self.t[self.i - 40:self.i + 40]
            self.i += 1
            r[k] = self.valor()
            self.esp()
            if self.t[self.i] == ",":
                self.i += 1

    def lista(self):
        self.i += 1
        r = []
        while True:
            self.esp()
            if self.t[self.i] == "]":
                self.i += 1
                return r
            r.append(self.valor())
            self.esp()
            if self.t[self.i] == ",":
                self.i += 1


def leer(texto, pos):
    return Lector(texto, pos).valor()


# ---------------------------------------------------------------- descarga de los archivos de la web

def archivos_js():
    vistos, pendientes, textos = set(), [], []
    for pagina in ("/", "/team-builder", "/battle-bot"):
        try:
            html = descargar(WEB + pagina)
        except Exception as e:  # noqa: BLE001
            print(f"  no se puede abrir {WEB + pagina}: {e}")
            continue
        pendientes += re.findall(r'(/_next/static/chunks/[\w\-./]+?\.js)', html)
    while pendientes:
        ruta = pendientes.pop()
        if ruta in vistos:
            continue
        vistos.add(ruta)
        try:
            texto = descargar(WEB + ruta)
        except Exception as e:  # noqa: BLE001
            print(f"  no se puede bajar {ruta}: {e}")
            continue
        textos.append(texto)
        pendientes += [("/_next/" + r) for r in re.findall(r'"(static/chunks/[\w\-.]+?\.js)"', texto)]
    print(f"{len(textos)} archivos JavaScript descargados de {WEB}")
    if not textos:
        raise Fallo(f"No se ha podido descargar nada de {WEB}")
    return textos


# ---------------------------------------------------------------- búsqueda de los datos por su forma

def mayor(textos, patron, desplazamiento=0, valido=lambda v: True):
    """Lee el valor que empieza en cada coincidencia de [patron] (+desplazamiento) y devuelve el más grande válido."""
    mejor = None
    for t in textos:
        for m in re.finditer(patron, t):
            try:
                v = leer(t, m.start() + desplazamiento)
            except Exception:  # noqa: BLE001
                continue
            if valido(v) and (mejor is None or len(v) > len(mejor)):
                mejor = v
    return mejor


def exigir(valor, que):
    if not valor:
        raise Fallo(f"No se encuentra {que}: la web ha cambiado y hay que revisar el script.")
    return valor


def buscar_pokemon(textos):
    # [{id:3,name:"Venusaur",dexNumber:3,types:["grass","poison"],baseStats:{...},abilities:[...],moves:[...],...},...]
    return exigir(mayor(
        textos, r'\[\{id:\d+,name:"[^"]+",dexNumber:\d+,types:\[',
        valido=lambda v: isinstance(v, list) and len(v) > 50
        and all(isinstance(p, dict) and "baseStats" in p and "moves" in p for p in v),
    ), "la lista de Pokémon")


def buscar_temporada(textos):
    # [{id:1,name:"Season M-1 - Regulation M-A",startDate:...,regulation:"M-A",rules:[...],isActive:!1},...]
    temporadas = mayor(
        textos, r'\[\{id:\d+,name:"Season',
        valido=lambda v: isinstance(v, list) and all(isinstance(x, dict) and "regulation" in x for x in v),
    )
    if not temporadas:
        print("AVISO: no se encuentra la lista de temporadas; la app no mostrará la regulación.")
        return None
    activa = next((x for x in temporadas if x.get("isActive")), None) \
        or max(temporadas, key=lambda x: x.get("startDate", ""))
    return {
        "temporada": re.sub(r"\s+", " ", activa.get("name", "")).strip(),
        "regulacion": activa.get("regulation"),
        "inicio": activa.get("startDate"),
        "finTemporada": activa.get("endDate"),
        "finRegulacion": activa.get("regulationEnd"),
        "reglas": activa.get("rules", []),
    }


CLAVE = r'(?:"[^"]+"|[A-Za-z_$][\w$]*)'


def buscar_movimientos(textos):
    # ={"Chilly Reception":{name:"Chilly Reception",type:"ice",category:"status",basePower:0,priority:0,...},...}
    v = mayor(
        textos, r'=\{' + CLAVE + r':\{name:"[^"]+",type:"[a-z]+",category:"(?:physical|special|status)",basePower:', 1,
        valido=lambda v: isinstance(v, dict) and len(v) > 100,
    )
    if not v:
        print("AVISO: no se encuentra la tabla de movimientos (prioridad y objetivo).")
    return v or {}


def buscar_objetos(textos):
    # ={"Life Orb":{name:"Life Orb",description:"...",...},...}; las habilidades llevan category antes de description.
    objetos = exigir(mayor(
        textos, r'=\{' + CLAVE + r':\{name:"[^"]+",description:"', 1,
        valido=lambda v: isinstance(v, dict) and len(v) > 50
        and any(isinstance(o, dict) and o.get("isMegaStone") for o in v.values()),
    ), "la lista de objetos")
    # Los que se pueden usar: "isItemAvailable",0,function(e){return X.has(e)||...}, con X=new Set([...]).
    permitidos = None
    for t in textos:
        m = re.search(r'"isItemAvailable",0,function\(\w+\)\{return ([\w$]+)\.has\(', t)
        if not m:
            continue
        for d in re.finditer(r'(?<![\w$.])' + re.escape(m.group(1)) + r'=new Set\(\[', t[:m.start()]):
            try:
                permitidos = set(leer(t, d.end() - 1))
            except Exception:  # noqa: BLE001
                pass
    if not permitidos:
        print("AVISO: no se encuentra la lista de objetos permitidos; se incluyen todos.")
        permitidos = set(objetos)
    return objetos, permitidos


def buscar_sets(textos):
    for t in textos:
        i = t.find('"USAGE_DATA",0,')
        if i >= 0:
            try:
                return leer(t, i + len('"USAGE_DATA",0,'))
            except Exception:  # noqa: BLE001
                pass
    print("AVISO: no se encuentran los sets sugeridos.")
    return {}


# Para reconocer cada diccionario en español sin depender de un solo nombre: basta con que acierte uno.
ANCLAS = {
    "moves": {"Flamethrower": "Lanzallamas", "Thunderbolt": "Rayo", "Protect": "Protección", "Earthquake": "Terremoto"},
    "abilities": {"Intimidate": "Intimidación", "Overgrow": "Espesura", "Levitate": "Levitación", "Blaze": "Mar Llamas"},
    "items": {"Leftovers": "Restos", "Sitrus Berry": "Baya Zidra", "Focus Sash": "Banda Focus", "Life Orb": "Vidasfera"},
    "natures": {"Adamant": "Firme", "Timid": "Miedosa", "Modest": "Modesta", "Jolly": "Alegre"},
}
ES = (" el ", " la ", " los ", " las ", " del ", " al ", " que ", " su ", " por ", " una ", "ñ", "ó")
OTROS = (" não ", "ção", "ões", " um ", " uma ", " il ", " della ", " di ", " le ", " les ", " des ", " est ",
         " der ", " die ", " und ", " the ")


def diccionarios(textos):
    """Todos los diccionarios exportados de texto a texto (a.exports={...} o a.exports=JSON.parse('...'))."""
    r = []
    for t in textos:
        for m in re.finditer(r"a\.exports=", t):
            if t[m.end():m.end() + 1] not in ("{", "J"):
                continue
            try:
                v = leer(t, m.end())
            except Exception:  # noqa: BLE001
                continue
            if isinstance(v, dict) and len(v) >= 20 and all(isinstance(x, str) for x in v.values()):
                r.append(v)
    return r


def traducciones(textos, claves):
    """claves: {"moves": nombres de movimientos en inglés, "abilities": ..., "items": ...}."""
    dics = diccionarios(textos)
    es = {}
    for tipo, anclas in ANCLAS.items():
        es[tipo] = next((d for d in dics if any(d.get(k) == v for k, v in anclas.items())), None)
        if es[tipo] is None:
            print(f"AVISO: sin traducción al español de {tipo}; se verán en inglés.")
    # Descripciones: diccionarios con las mismas claves, textos largos y que «suenan» a español.
    for tipo, nombres in claves.items():
        mejor, puntos = None, 0
        for d in dics:
            comunes = sum(1 for k in d if k in nombres)
            if comunes < len(d) * .6 or comunes < 20:
                continue
            valores = list(d.values())[:150]
            if sum(len(v) for v in valores) / len(valores) < 25:
                continue  # son nombres, no descripciones
            texto = " " + " ".join(valores).lower() + " "
            p = sum(texto.count(x) for x in ES) - 3 * sum(texto.count(x) for x in OTROS)
            if p > puntos:
                mejor, puntos = d, p
        es[tipo + "Desc"] = mejor
        if mejor is None:
            print(f"AVISO: sin descripciones en español de {tipo}; se verán en inglés.")
    return {k: v for k, v in es.items() if v}


# ---------------------------------------------------------------- montaje de datos.json

def montar(textos):
    pokemon_web = buscar_pokemon(textos)
    movimientos_web = buscar_movimientos(textos)
    objetos_web, permitidos = buscar_objetos(textos)
    sets_web = buscar_sets(textos)
    temporada = buscar_temporada(textos)

    def habilidades(lista):
        return [{"name": h["name"], "desc": h.get("description", ""), "hidden": bool(h.get("isHidden"))}
                for h in lista or []]

    def imagen(sprite):
        # "/sprites/oa-10308.png" -> "oa-10308"
        return os.path.splitext(os.path.basename(sprite))[0] if sprite else None

    movimientos, pokemon = {}, []
    for p in pokemon_web:
        # Los marcados como ocultos no están en el roster que enseña la web.
        if p.get("hidden"):
            continue
        for m in p["moves"]:
            if m["name"] not in movimientos:
                d = movimientos_web.get(m["name"], {})
                movimientos[m["name"]] = {
                    "type": m["type"], "cat": m["category"], "pow": m.get("power"), "acc": m.get("accuracy"),
                    "pp": m.get("pp"), "prio": d.get("priority", 0), "target": d.get("target"),
                    "desc": m.get("description", ""),
                }
        pokemon.append({
            "id": p["id"], "name": p["name"], "dex": p["dexNumber"], "sprite": imagen(p.get("sprite")),
            "types": p["types"], "stats": p["baseStats"],
            "abilities": habilidades(p["abilities"]), "moves": sorted(m["name"] for m in p["moves"]),
            "gen": p.get("generation", 0), "showdown": p.get("showdownName"),
            "forms": [{
                "name": f["name"], "sprite": imagen(f.get("sprite")), "types": f["types"], "stats": f["baseStats"],
                "abilities": habilidades(f.get("abilities")), "mega": bool(f.get("isMega")),
            } for f in p.get("forms") or []],
        })

    objetos = [{
        "name": n, "desc": o.get("description", ""), "mega": bool(o.get("isMegaStone")), "megaFor": o.get("forPokemon"),
    } for n, o in objetos_web.items() if isinstance(o, dict) and (n in permitidos or o.get("isMegaStone"))]

    ids = {p["id"] for p in pokemon}
    sets = {str(k): [{
        "name": s.get("name"), "nature": s.get("nature"), "ability": s.get("ability"), "item": s.get("item"),
        "moves": s.get("moves", []), "sp": s.get("sp"),
    } for s in v] for k, v in sets_web.items() if str(k).isdigit() and int(k) in ids}

    es = traducciones(textos, {
        "moves": set(movimientos),
        "abilities": {h["name"] for p in pokemon for h in p["abilities"] + [x for f in p["forms"] for x in f["abilities"]]},
        "items": {o["name"] for o in objetos},
    })

    meta = dict(temporada or {})
    meta["actualizado"] = date.today().isoformat()
    meta["fuente"] = WEB

    # Comprobaciones antes de escribir nada.
    if len(pokemon) < 50:
        raise Fallo(f"Solo salen {len(pokemon)} Pokémon: algo ha cambiado en la web.")
    if len(objetos) < 20:
        raise Fallo(f"Solo salen {len(objetos)} objetos: algo ha cambiado en la web.")
    sin_stats = [p["name"] for p in pokemon if len(p["stats"]) != 6]
    if sin_stats:
        raise Fallo(f"Pokémon sin las 6 estadísticas: {', '.join(sin_stats[:5])}")

    return {"meta": meta, "pokemon": pokemon, "moves": movimientos, "items": objetos, "sets": sets, "es": es}


# ---------------------------------------------------------------- resumen de cambios

def resumen(antes, ahora):
    lineas = []
    ma, mn = (antes or {}).get("meta", {}), ahora["meta"]
    if mn.get("temporada"):
        lineas.append(f"**{mn['temporada']}** (desde {mn.get('inicio')}, regulación hasta {mn.get('finRegulacion')})")
    if ma.get("regulacion") and ma.get("regulacion") != mn.get("regulacion"):
        lineas.append(f"Cambio de regulación: {ma.get('regulacion')} → {mn.get('regulacion')}")

    def cambio(titulo, viejos, nuevos):
        entran, salen = sorted(nuevos - viejos), sorted(viejos - nuevos)
        if entran:
            lineas.append(f"{titulo} nuevos ({len(entran)}): {', '.join(entran)}")
        if salen:
            lineas.append(f"{titulo} que salen ({len(salen)}): {', '.join(salen)}")

    if antes:
        cambio("Pokémon", {p["name"] for p in antes["pokemon"]}, {p["name"] for p in ahora["pokemon"]})
        cambio("Formas y megas", {f["name"] for p in antes["pokemon"] for f in p["forms"]},
               {f["name"] for p in ahora["pokemon"] for f in p["forms"]})
        cambio("Objetos", {o["name"] for o in antes["items"]}, {o["name"] for o in ahora["items"]})
        cambio("Movimientos", set(antes["moves"]), set(ahora["moves"]))
        mov_antes = {p["name"]: set(p["moves"]) for p in antes["pokemon"]}
        tocados = [p["name"] for p in ahora["pokemon"] if p["name"] in mov_antes and set(p["moves"]) != mov_antes[p["name"]]]
        if tocados:
            lineas.append(f"Pokémon con movimientos distintos ({len(tocados)}): {', '.join(tocados)}")
        stats_antes = {p["name"]: p["stats"] for p in antes["pokemon"]}
        st = [p["name"] for p in ahora["pokemon"] if p["name"] in stats_antes and p["stats"] != stats_antes[p["name"]]]
        if st:
            lineas.append(f"Pokémon con estadísticas distintas: {', '.join(st)}")
    lineas.append(f"Total: {len(ahora['pokemon'])} Pokémon, "
                  f"{sum(len(p['forms']) for p in ahora['pokemon'])} formas/megas, {len(ahora['items'])} objetos, "
                  f"{len(ahora['moves'])} movimientos, sets de {len(ahora['sets'])} Pokémon.")
    return lineas


# ---------------------------------------------------------------- imágenes

def imagenes(pokemon, todas=False):
    from PIL import Image  # pip install pillow

    carpeta = os.path.join(CARPETA_APP, "sprites")
    os.makedirs(carpeta, exist_ok=True)
    nombres = {p["sprite"] for p in pokemon if p["sprite"]} | \
        {f["sprite"] for p in pokemon for f in p["forms"] if f["sprite"]}

    def bajar(n):
        ruta = os.path.join(carpeta, f"{n}.webp")
        if os.path.exists(ruta) and not todas:
            return None
        try:
            img = Image.open(io.BytesIO(descargar(f"{WEB}/sprites/{n}.png", binario=True))).convert("RGBA")
        except Exception as e:  # noqa: BLE001
            return f"sin imagen {n}: {e}"
        caja = img.getbbox()
        if caja:
            img = img.crop(caja)
        # Las de la web son grandes (~130 KB): se guardan a 320 px en WebP, sin los bordes vacíos.
        img.thumbnail((320, 320), Image.LANCZOS)
        img.save(ruta, "WEBP", quality=92, method=4)
        return "ok"

    with ThreadPoolExecutor(8) as ex:
        res = list(ex.map(bajar, sorted(nombres)))
    for r in res:
        if r and r != "ok":
            print("  " + r)
    sobran = [f for f in os.listdir(carpeta) if f.endswith(".webp") and f[:-5] not in nombres]
    for f in sobran:
        os.remove(os.path.join(carpeta, f))
    return res.count("ok"), len(sobran)


def main():
    try:
        datos = montar(archivos_js())
    except Fallo as e:
        print(f"ERROR: {e}\nNo se ha cambiado nada.")
        sys.exit(1)

    ruta = os.path.join(CARPETA_APP, "datos.json")
    antes = None
    if os.path.exists(ruta):
        try:
            with open(ruta, encoding="utf-8") as f:
                antes = json.load(f)
        except Exception:  # noqa: BLE001
            pass

    # Peso de los Pokémon y banderas de los movimientos (contacto…) para la calculadora de daño.
    try:
        from enriquecer_datos import enriquecer
        sin_peso, sin_mov = enriquecer(datos)
        if sin_peso or sin_mov:
            print(f"Aviso: sin peso {sin_peso}, movimientos sin datos {sin_mov}")
    except Exception as e:  # noqa: BLE001
        print(f"Aviso: no se pudo añadir el peso y el contacto ({e}); la calculadora los dará por desconocidos.")

    # Si no cambia nada más que la fecha, se deja la fecha de antes para no crear cambios vacíos.
    def sin_fecha(d):
        return {**d, "meta": {**d.get("meta", {}), "actualizado": None}}
    if antes and sin_fecha(antes) == sin_fecha(datos):
        datos["meta"]["actualizado"] = antes.get("meta", {}).get("actualizado", datos["meta"]["actualizado"])

    with open(ruta, "w", encoding="utf-8") as f:
        json.dump(datos, f, ensure_ascii=False, separators=(",", ":"))
    nuevas, borradas = imagenes(datos["pokemon"], todas="--sprites" in sys.argv)

    lineas = resumen(antes, datos)
    lineas.append(f"Imágenes: {nuevas} descargadas, {borradas} borradas.")
    texto = "\n".join(f"- {linea}" for linea in lineas)
    print(texto)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write("## Datos de Campeones\n\n" + texto + "\n")


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    main()
