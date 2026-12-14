"""Genera el icono adaptable de Chup Chup a partir de chupchup-original.jpg.

Uso (desde cucharon-app/): python icono/generar.py
Quita el borde amarillo y las esquinas negras del dibujo, lo encoge para que la olla quepa en la
zona segura del icono adaptable (66 de 108 dp) y rellena el resto con el mismo naranja difuminado.
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

AQUI = Path(__file__).resolve().parent
ORIGEN = AQUI / "chupchup-original.jpg"
DESTINO = AQUI.parent / "app/src/main/res/drawable-nodpi/ic_launcher_imagen.png"
LADO = 432          # 108 dp a xxxhdpi
ESCALA = 0.60       # tamaño del dibujo dentro del icono

im = Image.open(ORIGEN).convert("RGB")
w, h = im.size

# Máscara sin el borde amarillo ni las esquinas negras, con el borde suavizado.
mascara = Image.new("L", (w, h), 0)
d = ImageDraw.Draw(mascara)
m = int(w * 0.07)
d.rounded_rectangle([m, m, w - m, h - m], radius=int(w * 0.17), fill=255)
mascara = mascara.filter(ImageFilter.GaussianBlur(w * 0.03))

# Fondo: degradado con los colores del propio dibujo junto a su borde, fila a fila, para que no se
# note dónde acaba el dibujo.
lado = int(LADO * ESCALA)
pos = (LADO - lado) // 2
fondo = Image.new("RGB", (LADO, LADO))
px = im.load()
color = px[int(w * 0.85), int(h * 0.08)]  # amarillo de arriba (sin vapor)
for y in range(LADO):
    # Fila del dibujo que cae a esta altura (fuera del dibujo, la primera o la última).
    fy = min(max((y - pos) / lado, 0.08), 0.92)
    iy = int(fy * h)
    # Junto al borde, saltando las líneas negras (asas, contorno) y las esquinas.
    muestras = [px[int(x * w), iy] for x in (0.03, 0.035, 0.04, 0.96, 0.965, 0.97)]
    muestras = [c for c in muestras if sum(c) > 300]
    color = tuple(sum(c[i] for c in muestras) // len(muestras) for i in range(3)) if muestras else color
    ImageDraw.Draw(fondo).line([(0, y), (LADO, y)], fill=color)
fondo = fondo.filter(ImageFilter.GaussianBlur(10))

dibujo = im.resize((lado, lado), Image.LANCZOS)
masc = mascara.resize((lado, lado), Image.LANCZOS)
fondo.paste(dibujo, (pos, pos), masc)

DESTINO.parent.mkdir(parents=True, exist_ok=True)
fondo.save(DESTINO, optimize=True)
print("Icono:", DESTINO)

if "--vista" in sys.argv:
    # Cómo queda con las formas más típicas de los lanzadores.
    vista = Image.new("RGB", (LADO * 3 + 80, LADO + 40), "white")
    for i, forma in enumerate(["circulo", "squircle", "cuadrado"]):
        mk = Image.new("L", (LADO, LADO), 0)
        dd = ImageDraw.Draw(mk)
        if forma == "circulo":
            dd.ellipse([LADO * 0.167, LADO * 0.167, LADO * 0.833, LADO * 0.833], fill=255)  # 72 dp visibles
        elif forma == "squircle":
            dd.rounded_rectangle([LADO * 0.167, LADO * 0.167, LADO * 0.833, LADO * 0.833], radius=LADO * 0.2, fill=255)
        else:
            dd.rounded_rectangle([LADO * 0.167, LADO * 0.167, LADO * 0.833, LADO * 0.833], radius=LADO * 0.06, fill=255)
        vista.paste(fondo, (20 + i * (LADO + 20), 20), mk)
    vista.save(sys.argv[sys.argv.index("--vista") + 1])
