"""Icono de Dexteca: una Pokédex roja abierta sobre fondo blanco.

Uso: python scripts/icono.py <carpeta de salida>
Genera ic_launcher_frente.png y ic_launcher_mono.png (432 px, para res/drawable-xxxhdpi) y vista_previa.png.
El dibujo ocupa el 82 % del centro para quedar dentro de la zona segura del icono adaptable."""
import sys
from PIL import Image, ImageDraw, ImageFont

S = 4  # sobremuestreo
L = 300 * S

def fuente(t):
    for f in ["C:/Windows/Fonts/arialbd.ttf", "C:/Windows/Fonts/segoeuib.ttf"]:
        try:
            return ImageFont.truetype(f, t)
        except OSError:
            pass
    return ImageFont.load_default()

def k(v):
    return round(v * S)

def dibujar():
    """Pokédex roja abierta."""
    im = Image.new("RGBA", (L, L), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    ROJO, OSC, NEG = (220, 40, 40), (160, 20, 25), (30, 30, 36)
    # tapa izquierda
    d.rounded_rectangle([k(52), k(70), k(150), k(230)], k(14), fill=ROJO, outline=NEG, width=k(5))
    # cuerpo derecho
    d.rounded_rectangle([k(150), k(70), k(248), k(230)], k(14), fill=OSC, outline=NEG, width=k(5))
    # bisagra
    d.rectangle([k(144), k(80), k(156), k(220)], fill=NEG)
    # lente azul grande
    d.ellipse([k(62), k(82), k(104), k(124)], fill=(255, 255, 255), outline=NEG, width=k(4))
    d.ellipse([k(68), k(88), k(98), k(118)], fill=(40, 140, 240))
    d.ellipse([k(74), k(93), k(84), k(103)], fill=(200, 235, 255))
    # lucecitas
    for i, c in enumerate([(240, 60, 60), (250, 210, 40), (60, 190, 80)]):
        d.ellipse([k(112 + i * 12), k(86), k(120 + i * 12), k(94)], fill=c, outline=NEG, width=k(1.5))
    # pantalla
    d.rounded_rectangle([k(66), k(140), k(136), k(200)], k(6), fill=(230, 230, 230), outline=NEG, width=k(4))
    d.rounded_rectangle([k(74), k(148), k(128), k(192)], k(4), fill=(120, 220, 190))
    # pantalla derecha y botones
    d.rounded_rectangle([k(164), k(96), k(234), k(140)], k(5), fill=(30, 60, 50), outline=NEG, width=k(3))
    for i in range(5):
        d.rounded_rectangle([k(164 + i * 14.5), k(154), k(175 + i * 14.5), k(166)], k(2), fill=(60, 140, 230), outline=NEG, width=k(1.5))
    d.rounded_rectangle([k(164), k(180), k(198), k(192)], k(3), fill=(240, 240, 240), outline=NEG, width=k(2))
    d.rounded_rectangle([k(204), k(180), k(234), k(192)], k(3), fill=(240, 240, 240), outline=NEG, width=k(2))
    return im


def main(carpeta):
    import os
    os.makedirs(carpeta, exist_ok=True)
    dib = dibujar()
    LADO = 432
    frente = Image.new("RGBA", (LADO, LADO), (0, 0, 0, 0))
    t = round(LADO * 0.82)
    p = dib.resize((t, t), Image.LANCZOS)
    frente.paste(p, ((LADO - t) // 2, (LADO - t) // 2), p)
    frente.save(os.path.join(carpeta, "ic_launcher_frente.png"))
    # Monocromo (iconos temáticos): las formas en blanco y los contornos negros como huecos.
    mono = Image.new("RGBA", (LADO, LADO), (0, 0, 0, 0))
    px, pm = frente.load(), mono.load()
    for y in range(LADO):
        for x in range(LADO):
            r, g, b, a = px[x, y]
            if a > 40 and (r + g + b) > 150:
                pm[x, y] = (255, 255, 255, a)
    mono.save(os.path.join(carpeta, "ic_launcher_mono.png"))
    # Vista previa: fondo blanco recortado en círculo, sobre gris.
    v = Image.new("RGBA", (LADO, LADO), (60, 60, 60, 255))
    c = Image.new("RGBA", (LADO, LADO), (255, 255, 255, 255))
    c.alpha_composite(frente)
    m = Image.new("L", (LADO, LADO), 0)
    ImageDraw.Draw(m).ellipse([24, 24, LADO - 25, LADO - 25], fill=255)
    v.paste(c, (0, 0), m)
    v.save(os.path.join(carpeta, "vista_previa.png"))


if __name__ == "__main__":
    main(sys.argv[1])
