"""Genera app/src/main/assets/estilo_oscuro.json: el estilo «dark» de OpenFreeMap recoloreado en azul noche.

El original es casi negro (tierra, agua y carreteras del mismo tono, nombres en gris oscuro) y el mapa apenas
se veía. Aquí el agua queda más oscura que la tierra, las fronteras, carreteras y aeropuertos se distinguen y los
nombres son claros y en español (name:es si existe).

Uso, desde la raíz del repositorio:  python -I radar-app/estilos/oscuro.py
"""
import json
import pathlib
import urllib.request

ORIGEN = "https://tiles.openfreemap.org/styles/dark"
DESTINO = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/estilo_oscuro.json"

TIERRA = "#1B2436"
AGUA = "#0C1424"
TEXTO = "#D5DCE8"
TEXTO_SUAVE = "#8E9AB2"
HALO = "#0C1424"

# Colores por capa: {id: {propiedad: valor}}
COLORES = {
    "background": {"background-color": TIERRA},
    "water": {"fill-color": AGUA},
    "waterway": {"line-color": "#16233A"},
    "landcover_ice_shelf": {"fill-color": "#26324A"},
    "landcover_glacier": {"fill-color": "#26324A"},
    "landuse_residential": {"fill-color": "#232D42", "fill-opacity": 0.7},
    "landcover_wood": {"fill-color": "#1C2B34"},
    "landuse_park": {"fill-color": "#1C2B34"},
    "building": {"fill-color": "#273249", "fill-outline-color": "#303C56"},
    "aeroway-area": {"fill-color": "#243049", "fill-opacity": 1},
    "aeroway-taxiway": {"line-color": "#3A4766"},
    "aeroway-runway-casing": {"line-color": "#4B5A7D"},
    "aeroway-runway": {"line-color": "#56658A"},
    "road_area_pier": {"fill-color": TIERRA},
    "road_pier": {"line-color": TIERRA},
    "highway_path": {"line-color": "#2A3550"},
    "highway_minor": {"line-color": "#2C3852"},
    "highway_major_casing": {"line-color": "#3A4766"},
    "highway_major_inner": {"line-color": "#323F5C"},
    "highway_major_subtle": {"line-color": "#2E3A55"},
    "highway_motorway_casing": {"line-color": "#4A5878"},
    "highway_motorway_inner": {"line-color": "#3B4868"},
    "highway_motorway_subtle": {"line-color": "#34405E"},
    "railway_transit": {"line-color": "#2E3A55"},
    "railway_transit_dashline": {"line-color": TIERRA},
    "railway_minor": {"line-color": "#2E3A55"},
    "railway_minor_dashline": {"line-color": TIERRA},
    "railway": {"line-color": "#33405C"},
    "railway_dashline": {"line-color": TIERRA},
    "boundary_state": {"line-color": "#3F4C69"},
    "boundary_country_z0-4": {"line-color": "#7383A6"},
    "boundary_country_z5-": {"line-color": "#7383A6"},
    "water_name": {"text-color": "#5D7CAA", "text-halo-color": HALO},
    "highway_name_other": {"text-color": TEXTO_SUAVE, "text-halo-color": HALO},
    "highway_name_motorway": {"text-color": TEXTO_SUAVE},
    "place_other": {"text-color": TEXTO_SUAVE, "text-halo-color": HALO},
    "place_suburb": {"text-color": TEXTO_SUAVE, "text-halo-color": HALO},
    "place_village": {"text-color": "#AEB8CC", "text-halo-color": HALO},
    "place_town": {"text-color": TEXTO, "text-halo-color": HALO},
    "place_city": {"text-color": TEXTO, "text-halo-color": HALO},
    "place_city_large": {"text-color": "#EEF2F8", "text-halo-color": HALO},
    "place_state": {"text-color": TEXTO_SUAVE, "text-halo-color": HALO},
    "place_country_other": {"text-color": "#C3CCDC", "text-halo-color": HALO},
    "place_country_minor": {"text-color": "#C3CCDC", "text-halo-color": HALO},
    "place_country_major": {"text-color": "#C3CCDC", "text-halo-color": HALO},
}

# Nombres en español si los hay; si no, en alfabeto latino; si no, el local.
NOMBRE = ["coalesce", ["get", "name:es"], ["get", "name:latin"], ["get", "name"]]


def main():
    peticion = urllib.request.Request(ORIGEN, headers={"User-Agent": "Radar-estilo/1.0"})
    estilo = json.load(urllib.request.urlopen(peticion, timeout=30))
    estilo["name"] = "Radar oscuro"
    vistos = set()
    for capa in estilo["layers"]:
        cid = capa["id"]
        for prop, valor in COLORES.get(cid, {}).items():
            capa.setdefault("paint", {})[prop] = valor
            vistos.add(cid)
        layout = capa.get("layout", {})
        if "text-field" in layout and "name" in json.dumps(layout["text-field"]):
            layout["text-field"] = NOMBRE
        if cid.startswith("boundary_country"):
            capa["paint"]["line-width"] = ["interpolate", ["linear"], ["zoom"], 2, 0.8, 6, 1.4, 10, 2]
        if cid.startswith("place_") and "text-halo-width" not in capa.get("paint", {}):
            capa["paint"]["text-halo-width"] = 1.4
    faltan = set(COLORES) - vistos
    if faltan:
        print("Aviso: el estilo original ya no tiene estas capas:", ", ".join(sorted(faltan)))
    DESTINO.parent.mkdir(parents=True, exist_ok=True)
    DESTINO.write_text(json.dumps(estilo, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print("Escrito", DESTINO, f"({len(estilo['layers'])} capas)")


if __name__ == "__main__":
    main()
