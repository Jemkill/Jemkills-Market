"""Añade a datos.json lo que championslab no trae y necesita la calculadora de daño: el peso de cada Pokémon
(y de cada mega) y, de cada movimiento, si hace contacto, sus demás «banderas» (puño, mordisco, pulso, corte,
sonido…), cuántos golpes da, si tiene retroceso y si tiene efecto secundario (para Potencia Bruta).

Sale de los datos públicos de Pokémon Showdown. Se ejecuta solo al final de extraer_datos.py, o a mano:
    python scripts/enriquecer_datos.py
"""
import json
import os
import re
import sys
import urllib.request

CARPETA_APP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
WEB = "https://play.pokemonshowdown.com/data/"
BANDERAS = ["contact", "punch", "bite", "pulse", "slicing", "sound", "bullet", "wind"]


def bajar(nombre):
    req = urllib.request.Request(WEB + nombre, headers={"User-Agent": "Mozilla/5.0 (lector personal sin conexion)"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.load(r)


def clave(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


def clave_forma(nombre):
    """«Mega Charizard X» → «charizardmegax», como en Showdown."""
    if nombre.startswith("Mega "):
        partes = nombre[5:].split(" ")
        base = " ".join(p for p in partes if len(p) > 1)
        letra = "".join(p for p in partes if len(p) == 1)
        return clave(base) + "mega" + clave(letra)
    return clave(nombre)


def peso_de(pokedex, *candidatos):
    for c in candidatos:
        if c and c in pokedex and "weightkg" in pokedex[c]:
            return pokedex[c]["weightkg"]
    return None


def enriquecer(datos):
    pokedex = bajar("pokedex.json")
    movimientos = bajar("moves.json")
    sin_peso, sin_mov = [], []

    for p in datos["pokemon"]:
        nombre = p.get("showdown") or p["name"]
        k = clave(nombre)
        # Meowstic-M → meowstic; Tauros-Paldea → taurospaldeacombat…
        candidatos = [k, clave(re.sub(r"-[MF]$", "", nombre)), k + "combat"]
        p["weight"] = peso_de(pokedex, *candidatos)
        if p["weight"] is None:
            sin_peso.append(p["name"])
        for f in p.get("forms", []):
            f["weight"] = peso_de(pokedex, clave_forma(f["name"])) or p["weight"]

    for nombre, m in datos["moves"].items():
        s = movimientos.get(clave(nombre))
        if not s:
            sin_mov.append(nombre)
            continue
        banderas = [b for b in BANDERAS if s.get("flags", {}).get(b)]
        m["flags"] = banderas
        golpes = s.get("multihit")
        if golpes:
            m["hits"] = golpes if isinstance(golpes, list) else [golpes, golpes]
        if s.get("recoil") or s.get("hasCrashDamage"):
            m["recoil"] = True
        if s.get("secondary") or s.get("secondaries"):
            m["secondary"] = True

    return sin_peso, sin_mov


def main():
    ruta = os.path.join(CARPETA_APP, "datos.json")
    with open(ruta, encoding="utf-8") as f:
        datos = json.load(f)
    sin_peso, sin_mov = enriquecer(datos)
    with open(ruta, "w", encoding="utf-8") as f:
        json.dump(datos, f, ensure_ascii=False, separators=(",", ":"))
    print(f"Peso y banderas añadidos. Sin peso: {sin_peso or 'ninguno'}. Movimientos sin datos: {sin_mov or 'ninguno'}.")


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    main()
