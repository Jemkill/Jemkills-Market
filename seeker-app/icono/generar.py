"""Genera el icono de Seeker (capas del icono adaptable de Android + monocroma para Material You)
y una vista previa SVG. Las formas están en píxeles del dibujo original (1268 de ancho); el lienzo del
icono adaptable (108 dp) es de 1710 unidades, así que el cuadrado del dibujo (1140) ocupa los 72 dp
visibles. Uso, desde la raíz del repo: python seeker-app/icono/generar.py"""
import math, os

AQUI = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(AQUI, "..", "app", "src", "main", "res", "drawable")
V = 1710
TX, TY = 220, 237          # del dibujo original al lienzo
ESCALA_FRENTE = 1.0        # el dibujo tal cual: la esquina de la etiqueta queda justo dentro del círculo seguro

OSCURO, NARANJA, TEJA, CREMA, CHISPA, CORDEL = "#231C19", "#F98B4E", "#D45726", "#F8EAE0", "#FCE3BC", "#EBB497"

def circulo(cx, cy, r):
    return f"M{cx - r},{cy} a{r},{r} 0 1,0 {2 * r},0 a{r},{r} 0 1,0 {-2 * r},0 Z"

FONDO = [
    dict(d=f"M-400,-400 L1600,-400 L1600,1600 L-400,1600 Z", fill=OSCURO),
    dict(d="M-400,-400 L790,-400 L785,48 C760,200 600,260 480,310 C330,370 300,470 250,560 "
           "C200,640 140,670 65,678 L-400,690 Z", fill=NARANJA),
    dict(d="M312,1190 C380,1060 480,990 650,970 C820,950 900,900 980,820 C1060,740 1120,720 1205,710 "
           "L1600,705 L1600,1600 L250,1600 Z", fill=TEJA),
]

ETIQUETA = ("M840,368 L960,338 Q985,336 1000,356 L1130,520 Q1145,545 1122,565 L1000,682 Q975,700 952,680 "
            "L812,505 Q800,488 806,470 Z")
CORAZON = ("M990,605 L905,555 C870,530 885,470 930,480 C945,483 955,495 960,505 C970,470 1020,460 1040,495 "
           "C1050,515 1045,535 1035,550 Z")
CARRITO = ("M498,528 L540,548 L752,548 Q770,550 764,568 L735,658 Q731,668 720,668 L550,668 Q538,668 535,656 Z "
           + circulo(572, 718, 33) + " " + circulo(690, 718, 33))
ARO = circulo(607, 605, 283) + " " + circulo(607, 605, 217)
LINEAS = lambda color: [
    dict(d="M810,810 L958,958", stroke=color, w=88),          # mango de la lupa
    dict(d="M475,513 L508,513", stroke=color, w=36),          # asa del carrito
]
CHISPAS = lambda color: [
    dict(d="M322,228 L366,316", stroke=color, w=46),
    dict(d="M212,312 L298,372", stroke=color, w=48),
    dict(d="M188,446 L266,455", stroke=color, w=46),
]

FRENTE = (
    [dict(d=ETIQUETA + " " + circulo(885, 397, 22), fill=NARANJA, evenodd=True),
     dict(d=CORAZON, fill=CREMA),
     dict(d="M735,360 C760,290 840,280 868,330 L885,395", stroke=CORDEL, w=18),
     dict(d=circulo(607, 605, 217), fill=OSCURO),
     dict(d=ARO, fill=CREMA, evenodd=True),
     dict(d=CARRITO, fill=CREMA)]
    + LINEAS(CREMA) + CHISPAS(CHISPA)
)
# Monocroma (Material You la tiñe): solo la silueta, con el corazón y el agujero de la etiqueta vacíos.
BLANCO = "#FFFFFF"
MONO = (
    [dict(d=ETIQUETA + " " + CORAZON + " " + circulo(885, 397, 22), fill=BLANCO, evenodd=True),
     dict(d=ARO, fill=BLANCO, evenodd=True),
     dict(d=CARRITO, fill=BLANCO)]
    + LINEAS(BLANCO) + CHISPAS(BLANCO)
)

def grupo(escala):
    piv = V / 2
    return (f'pivotX="{piv}" pivotY="{piv}" scaleX="{escala}" scaleY="{escala}"', f"translate({piv},{piv}) scale({escala}) translate({-piv},{-piv})")

def android(formas, escala, nombre):
    attrs, _ = grupo(escala)
    sal = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- Generado por seeker-app/icono/generar.py: no editar a mano. -->',
           f'<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" '
           f'android:height="108dp" android:viewportWidth="{V}" android:viewportHeight="{V}">',
           f'    <group android:{attrs.replace(" ", " android:")}>',
           f'        <group android:translateX="{TX}" android:translateY="{TY}">']
    for f in formas:
        p = f'            <path android:pathData="{f["d"]}"'
        if "fill" in f:
            p += f' android:fillColor="{f["fill"]}"'
            if f.get("evenodd"): p += ' android:fillType="evenOdd"'
        else:
            p += f' android:strokeColor="{f["stroke"]}" android:strokeWidth="{f["w"]}" android:strokeLineCap="round" android:strokeLineJoin="round"'
        sal.append(p + " />")
    sal += ["        </group>", "    </group>", "</vector>", ""]
    open(os.path.join(RES, nombre), "w", encoding="utf-8", newline="\n").write("\n".join(sal))

def svg(capas, nombre, mascara=True):
    cuerpo = []
    for formas, escala in capas:
        _, t = grupo(escala)
        cuerpo.append(f'<g transform="{t} translate({TX},{TY})">')
        for f in formas:
            if "fill" in f:
                cuerpo.append(f'<path d="{f["d"]}" fill="{f["fill"]}" fill-rule="{"evenodd" if f.get("evenodd") else "nonzero"}"/>')
            else:
                cuerpo.append(f'<path d="{f["d"]}" fill="none" stroke="{f["stroke"]}" stroke-width="{f["w"]}" stroke-linecap="round"/>')
        cuerpo.append("</g>")
    clip = f'<clipPath id="m"><circle cx="{V/2}" cy="{V/2}" r="{V/3}"/></clipPath>' if mascara else ""
    open(os.path.join(AQUI, nombre), "w", encoding="utf-8").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {V} {V}" width="512" height="512">{clip}'
        f'<g {"clip-path=\"url(#m)\"" if mascara else ""}>{"".join(cuerpo)}</g></svg>')

android(FONDO, 1, "ic_launcher_fondo.xml")
android(FRENTE, ESCALA_FRENTE, "ic_launcher_frente.xml")
android(MONO, ESCALA_FRENTE, "ic_launcher_mono.xml")
svg([(FONDO, 1), (FRENTE, ESCALA_FRENTE)], "seeker.svg")
svg([(FONDO, 1), (FRENTE, ESCALA_FRENTE)], "seeker-completo.svg", mascara=False)
svg([([dict(d="M-400,-400 L1600,-400 L1600,1600 L-400,1600 Z", fill="#33402F")], 1), (MONO, ESCALA_FRENTE)], "monocromo.svg")
print("Hecho")
