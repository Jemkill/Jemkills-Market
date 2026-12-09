"""Icono de Campeones: Poké Ball con aro de colores y cinta «CHAMPIONS» (inspirado en el logo del Mundial)."""
import sys
from PIL import Image, ImageDraw, ImageFont

S = 4            # supermuestreo
T = 432          # lado final (108 dp a xxxhdpi)
W = T * S
C = W / 2
ROJO, BLANCO, NEGRO, AZUL_OSCURO = (227, 53, 13), (255, 255, 255), (30, 30, 36), (24, 40, 84)
ARO = [(0, 114, 206), (0, 166, 81), (255, 199, 44), (237, 28, 36)]  # azul, verde, amarillo, rojo


def dibujar(mono: bool) -> Image.Image:
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    col = (lambda c: (255, 255, 255, 255)) if mono else (lambda c: c + (255,))
    k = lambda v: round(v * S * 0.88)  # px finales -> px de trabajo (todo dentro de la zona segura)

    # Aro de colores en cuatro tramos (con huecos pequeños), como el del logo del Mundial.
    r_ext, grosor = k(142), k(20)
    caja = [C - r_ext, C - r_ext, C + r_ext, C + r_ext]
    for i, c in enumerate(ARO):
        ini = 200 + i * 90
        d.arc(caja, ini + 4, ini + 86, fill=col(c), width=grosor)

    # Poké Ball.
    r = k(112)
    caja = [C - r, C - r, C + r, C + r]
    if mono:
        d.ellipse(caja, outline=col(BLANCO), width=k(10))
    else:
        d.ellipse(caja, fill=col(BLANCO))
        d.pieslice(caja, 180, 360, fill=col(ROJO))
        d.ellipse(caja, outline=col(NEGRO), width=k(9))
    banda = k(14)
    d.rectangle([C - r, C - banda / 2, C + r, C + banda / 2], fill=col(NEGRO) if not mono else col(BLANCO))
    rb = k(34)
    d.ellipse([C - rb, C - rb, C + rb, C + rb], fill=col(NEGRO) if not mono else col(BLANCO))
    rb2 = k(22)
    if mono:
        d.ellipse([C - rb2, C - rb2, C + rb2, C + rb2], fill=(0, 0, 0, 0))
    else:
        d.ellipse([C - rb2, C - rb2, C + rb2, C + rb2], fill=col(BLANCO), outline=col(NEGRO), width=k(5))

    # Cinta con el texto, en la parte de abajo de la bola.
    fuente = ImageFont.truetype("C:/Windows/Fonts/ariblk.ttf", k(40))
    texto = "CHAMPIONS"
    x0, y0, x1, y1 = d.textbbox((0, 0), texto, font=fuente)
    tw, th = x1 - x0, y1 - y0
    cy = C + k(70)
    ancho, alto = tw + k(28), th + k(24)
    cinta = [C - ancho / 2, cy - alto / 2, C + ancho / 2, cy + alto / 2]
    if mono:
        d.rounded_rectangle(cinta, radius=k(12), fill=(0, 0, 0, 0))
        d.text((C - tw / 2 - x0, cy - th / 2 - y0), texto, font=fuente, fill=col(BLANCO))
    else:
        d.rounded_rectangle(cinta, radius=k(12), fill=col(AZUL_OSCURO), outline=col(BLANCO), width=k(5))
        d.text((C - tw / 2 - x0, cy - th / 2 - y0), texto, font=fuente, fill=col(BLANCO))
    return img.resize((T, T), Image.LANCZOS)


salida = sys.argv[1]
dibujar(False).save(f"{salida}/ic_launcher_frente.png")
dibujar(True).save(f"{salida}/ic_launcher_mono.png")
# Vista previa con la máscara redonda del lanzador sobre fondo blanco.
prev = Image.new("RGBA", (T, T), (255, 255, 255, 255))
prev.alpha_composite(dibujar(False))
mask = Image.new("L", (T, T), 0)
ImageDraw.Draw(mask).ellipse([T * 18 / 108, T * 18 / 108, T * 90 / 108, T * 90 / 108], fill=255)
fondo = Image.new("RGBA", (T, T), (60, 60, 60, 255))
fondo.paste(prev, mask=mask)
fondo.save(f"{salida}/vista_previa.png")
