import sys
from PIL import Image, ImageFilter, ImageDraw, ImageFont
d = sys.argv[1]
W, H = 1080, 2400
orig = Image.open(f"{d}/original.jpg").convert("RGB")
suj = Image.open(f"{d}/sujeto.png").convert("RGBA")
ow, oh = orig.size
# base: foto ampliada y muy desenfocada para rellenar arriba
s0 = H / oh
big = orig.resize((round(ow*s0), H), Image.LANCZOS)
x0 = (big.width - W)//2
base = None
# foto nítida a escala 1.2, pegada abajo y centrada en el gato
s = 1.2
fw, fh = round(ow*s), round(oh*s)
foto = orig.resize((fw, fh), Image.LANCZOS)
sujr = suj.resize((fw, fh), Image.LANCZOS)
cx = round((201+961)/2*s)
left = max(0, min(fw-W, cx - W//2))
top = H - fh
foto = foto.crop((left, 0, left+W, fh))
sujr = sujr.crop((left, 0, left+W, fh))
# fundido suave del borde superior de la foto nítida
mask = Image.new("L", (W, fh), 255)
dr = ImageDraw.Draw(mask)
fade = 260
for y in range(fade):
    dr.line([(0, y), (W, y)], fill=round(255*y/fade))
# relleno superior: la franja limpia de arriba de la foto estirada hacia arriba y desenfocada
franja = foto.crop((0, 0, W, 12)).resize((W, H), Image.BILINEAR).filter(ImageFilter.GaussianBlur(40))
fondo = franja.copy()
fondo.paste(foto, (0, top), mask)
capa = Image.new("RGBA", (W, H), (0, 0, 0, 0))
capa.paste(sujr, (0, top))
fondo.save(f"{d}/fondo.jpg", quality=95)
capa.save(f"{d}/sujeto_1080x2400.png")
print("top", top, "left", left, "bbox sujeto", capa.getbbox())
# comprobación del recorte sobre magenta
chk = Image.new("RGBA", suj.size, (255, 0, 255, 255)); chk.alpha_composite(suj)
chk.convert("RGB").save(f"{d}/../comprobar_recorte.jpg", quality=90)
# vista previa: fondo + reloj + sujeto
prev = fondo.convert("RGBA")
txt = Image.new("RGBA", (W, H), (0, 0, 0, 0))
t = ImageDraw.Draw(txt)
fr = ImageFont.truetype("C:/Windows/Fonts/segoeuil.ttf", 330)
fd = ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf", 54)
t.text((W/2, 1080), "12:30", font=fr, anchor="ms", fill=(255, 255, 255, 240))
t.text((W/2, 700), "jueves, 3 de diciembre", font=fd, anchor="ms", fill=(255, 255, 255, 230))
sh = txt.filter(ImageFilter.GaussianBlur(8)); 
shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0)); shadow.putalpha(sh.getchannel("A").point(lambda a: a*0.35))
prev.alpha_composite(shadow); prev.alpha_composite(txt); prev.alpha_composite(capa)
prev.convert("RGB").save(f"{d}/../vista-previa.jpg", quality=92)
