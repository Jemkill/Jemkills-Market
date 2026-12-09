"""Saca los datos de Pokémon Champions de championslab.xyz y los deja en la app.

Uso (desde la raíz del repositorio):
    python champions-app/scripts/extraer_datos.py

La web es una app de Next.js que lleva todos los datos metidos en sus archivos JavaScript. Este script
descarga esos archivos, busca dentro los objetos que interesan (por marcas de texto, porque los nombres
de los archivos cambian en cada despliegue), los convierte a JSON y escribe:
  - app/src/main/assets/datos.json   (Pokémon, movimientos, objetos, sets y traducciones al español)
  - app/src/main/assets/sprites/<id>.png
Cuando empiece una temporada nueva basta con volver a ejecutarlo y subir los cambios.
"""

import json
import os
import re
import sys
import time
import urllib.request

WEB = "https://championslab.xyz"
CARPETA_APP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
CABECERAS = {"User-Agent": "Mozilla/5.0 (datos para uso personal)"}


def descargar(url, binario=False):
    for intento in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=CABECERAS), timeout=60) as r:
                datos = r.read()
                return datos if binario else datos.decode("utf-8")
        except Exception as e:  # noqa: BLE001
            if intento == 3:
                raise
            print(f"  reintento {url}: {e}")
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


def buscar(textos, marca):
    for t in textos:
        i = t.find(marca)
        if i >= 0:
            return t, i
    raise SystemExit(f"No se encuentra «{marca}»: la web ha cambiado, hay que revisar el script.")


def modulo_con(textos, clave, valor):
    """Devuelve el diccionario exportado (a.exports={...}) que contiene "clave":"valor"."""
    for t in textos:
        for patron in (f'{clave}:"{valor}"', f'"{clave}":"{valor}"', f'\\"{clave}\\":\\"{valor}\\"'):
            i = t.find(patron)
            while i >= 0:
                ini = t.rfind("a.exports=", 0, i)
                if ini >= 0:
                    try:
                        obj = leer(t, ini + len("a.exports="))
                        if isinstance(obj, dict) and obj.get(clave.strip('"')) == valor:
                            return obj
                    except Exception:  # noqa: BLE001
                        pass
                i = t.find(patron, i + 1)
    raise SystemExit(f"No se encuentra el diccionario con {clave} = {valor}")


# ---------------------------------------------------------------- descarga de los archivos de la web

def archivos_js():
    vistos, pendientes, textos = set(), [], []
    for pagina in ("/", "/team-builder", "/battle-bot"):
        html = descargar(WEB + pagina)
        pendientes += re.findall(r'(/_next/static/chunks/[\w\-./]+?\.js)', html)
    while pendientes:
        ruta = pendientes.pop()
        if ruta in vistos:
            continue
        vistos.add(ruta)
        texto = descargar(WEB + ruta)
        textos.append(texto)
        pendientes += [("/_next/" + r) for r in re.findall(r'"(static/chunks/[\w\-.]+?\.js)"', texto)]
    print(f"{len(textos)} archivos JavaScript descargados")
    return textos


def main():
    textos = archivos_js()

    t, i = buscar(textos, '[{id:3,name:"Venusaur"')
    pokemon_web = leer(t, i)
    t, i = buscar(textos, 'let D={"Chilly Reception"')
    movimientos_web = leer(t, i + len("let D="))
    t, i = buscar(textos, 'let m={"Life Orb"')
    objetos_web = leer(t, i + len("let m="))
    fin = t.find('"Mirror Herb"]);', i)
    permitidos = set(leer(t, t.rfind("new Set([", 0, fin) + len("new Set(")))
    t, i = buscar(textos, '"USAGE_DATA",0,')
    sets_web = leer(t, i + len('"USAGE_DATA",0,'))

    es = {
        "moves": modulo_con(textos, "Flamethrower", "Lanzallamas"),
        "abilities": modulo_con(textos, "Overgrow", "Espesura"),
        "items": modulo_con(textos, "Sitrus Berry", "Baya Zidra"),
        "natures": modulo_con(textos, "Adamant", "Firme"),
    }
    # Las descripciones en español se reconocen por el principio del texto.
    es["movesDesc"] = modulo_por_inicio(textos, "Absorb", "Un ataque que absorbe")
    es["abilitiesDesc"] = modulo_por_inicio(textos, "Overgrow", "Potencia sus movimientos de tipo Planta")
    es["itemsDesc"] = modulo_por_inicio(textos, "Sitrus Berry", "Los Pokémon pueden llevarla")

    def habilidades(lista):
        return [{"name": h["name"], "desc": h.get("description", ""), "hidden": bool(h.get("isHidden"))} for h in lista or []]

    def numero(sprite):
        # "/sprites/oa-10308.png" -> "oa-10308"
        return os.path.splitext(os.path.basename(sprite))[0] if sprite else None

    movimientos = {}
    pokemon = []
    for p in pokemon_web:
        for m in p["moves"]:
            if m["name"] not in movimientos:
                d = movimientos_web.get(m["name"], {})
                movimientos[m["name"]] = {
                    "type": m["type"], "cat": m["category"], "pow": m.get("power"), "acc": m.get("accuracy"),
                    "pp": m.get("pp"), "prio": d.get("priority", 0), "target": d.get("target"),
                    "desc": m.get("description", ""),
                }
        pokemon.append({
            "id": p["id"], "name": p["name"], "dex": p["dexNumber"], "sprite": numero(p.get("sprite")), "types": p["types"], "stats": p["baseStats"],
            "abilities": habilidades(p["abilities"]), "moves": sorted(m["name"] for m in p["moves"]),
            "gen": p.get("generation", 0), "hidden": bool(p.get("hidden")), "showdown": p.get("showdownName"),
            "forms": [{
                "name": f["name"], "sprite": numero(f.get("sprite")), "types": f["types"], "stats": f["baseStats"],
                "abilities": habilidades(f.get("abilities")), "mega": bool(f.get("isMega")),
            } for f in p.get("forms") or []],
        })

    objetos = [{
        "name": n, "desc": o.get("description", ""), "mega": bool(o.get("isMegaStone")), "megaFor": o.get("forPokemon"),
    } for n, o in objetos_web.items() if n in permitidos or o.get("isMegaStone")]

    sets = {str(k): [{
        "name": s.get("name"), "nature": s.get("nature"), "ability": s.get("ability"), "item": s.get("item"),
        "moves": s.get("moves", []), "sp": s.get("sp"),
    } for s in v] for k, v in sets_web.items()}

    datos = {"pokemon": pokemon, "moves": movimientos, "items": objetos, "sets": sets, "es": es}
    os.makedirs(os.path.join(CARPETA_APP, "sprites"), exist_ok=True)
    with open(os.path.join(CARPETA_APP, "datos.json"), "w", encoding="utf-8") as f:
        json.dump(datos, f, ensure_ascii=False, separators=(",", ":"))
    print(f"{len(pokemon)} Pokémon, {len(movimientos)} movimientos, {len(objetos)} objetos, {len(sets)} con sets")

    # Las imágenes de la web son grandes (~130 KB): se guardan reducidas a 320 px en WebP (sin los bordes vacíos).
    from PIL import Image  # pip install pillow
    import io
    ids = {p["sprite"] for p in pokemon if p["sprite"]} | {f["sprite"] for p in pokemon for f in p["forms"] if f["sprite"]}
    nuevos = 0
    for n in sorted(ids):
        ruta = os.path.join(CARPETA_APP, "sprites", f"{n}.webp")
        if os.path.exists(ruta) and "--sprites" not in sys.argv:
            continue
        try:
            img = Image.open(io.BytesIO(descargar(f"{WEB}/sprites/{n}.png", binario=True))).convert("RGBA")
            caja = img.getbbox()
            if caja:
                img = img.crop(caja)
            img.thumbnail((320, 320), Image.LANCZOS)
            img.save(ruta, "WEBP", quality=92, method=6)
            nuevos += 1
        except Exception as e:  # noqa: BLE001
            print(f"  sin sprite {n}: {e}")
    print(f"{len(ids)} sprites ({nuevos} descargados ahora)")


def modulo_por_inicio(textos, clave, inicio):
    for t in textos:
        for m in re.finditer(r"a\.exports=", t):
            if t.find(inicio, m.end(), m.end() + 400000) < 0:
                continue
            try:
                obj = leer(t, m.end())
            except Exception:  # noqa: BLE001
                continue
            if isinstance(obj, dict) and str(obj.get(clave, "")).startswith(inicio):
                return obj
    raise SystemExit(f"No se encuentra el diccionario de descripciones con {clave} = {inicio}…")


if __name__ == "__main__":
    main()
