# Dibuja las cifras del reloj a mano: trazo fino, extremos redondeados, muy estrechas (como el reloj de HyperOS)
import sys, math
from PIL import Image, ImageDraw, ImageFont
d = sys.argv[1]; ls = f"{d}/fuente/lockstyle"
COLOR = (149, 83, 26)                 # naranja medido en la captura (#95531A), opaco
CW, CH, ST, SS = 190, 945, 30, 4      # celda, alto, grosor del trazo, supermuestreo
m = ST/2 + 8
x0, x1, y0, y1 = m, CW - m, ST/2 + 2, CH - ST/2 - 2
cx, ym, R = (x0+x1)/2, (y0+y1)/2, (x1-x0)/2
def arc(c, r, a0, a1, n=40):
    return [(c[0]+r*math.cos(math.radians(a0+(a1-a0)*i/n)), c[1]+r*math.sin(math.radians(a0+(a1-a0)*i/n))) for i in range(n+1)]
def L(*p): return list(p)
top = lambda yc: arc((cx, yc), R, 180, 360)      # izquierda -> arriba -> derecha
bot = lambda yc: arc((cx, yc), R, 0, 180)        # derecha -> abajo -> izquierda
D = {
 "0": [top(y0+R) + bot(y1-R) + [(x0, y0+R)]],
 "1": [L((x0+15, y0+150), (cx+25, y0), (cx+25, y1))],
 "2": [top(y0+R) + L((x1, y0+R+170), (x0, y1), (x1, y1))],
 "3": [top(y0+R) + arc((cx, ym-R), R, 0, 90)[:1] + arc((cx, ym-R), R, 0, 90),
       arc((cx, ym+R), R, 270, 360) + bot(y1-R)],
 "4": [L((x0, y0), (x0, y0+0.66*(y1-y0)), (x1, y0+0.66*(y1-y0))), L((x1-30, y0+0.33*(y1-y0)), (x1-30, y1))],
 "5": [L((x1, y0), (x0, y0), (x0, ym-30)) + arc((cx, ym-30+R), R, 270, 360) + bot(y1-R)],
 "6": [arc((cx, y0+R), R, 0, -180)[::-1][::-1] , L((x0, y0+R), (x0, y1-R)) + bot(y1-R)[::-1][::-1] ,
       bot(y1-R) [:1] + L((x1, y1-R), (x1, ym+R)) + arc((cx, ym+R), R, 0, -180)],
 "7": [L((x0, y0), (x1, y0), (cx-10, y1))],
 "8": [top(y0+R) + bot(ym-R) + [(x0, y0+R)], top(ym+R) + bot(y1-R) + [(x0, ym+R)]],
 "9": [top(y0+R) + L((x1, y1-R)) + bot(y1-R), arc((cx, y0+R), R, 180, 0)[:1] + L((x0, y0+R), (x0, ym-R)) + arc((cx, ym-R), R, 180, 0)],
}
# 6: arco superior derecha->izquierda, bajada izquierda, panza inferior completa
D["6"] = [arc((cx, y0+R), R, 0, -180) + L((x0, y1-R)) + arc((cx, y1-R), R, 180, 0) + L((x1, ym+R)) + arc((cx, ym+R), R, 0, -180)]
D["3"] = [top(y0+R) + L((x1, ym-R)) + arc((cx, ym-R), R, 0, 90), arc((cx, ym+R), R, 270, 360) + L((x1, y1-R)) + bot(y1-R)]
def dibuja(trazos, w):
    im = Image.new("L", (w*SS, CH*SS), 0); dr = ImageDraw.Draw(im); r = ST*SS/2
    for t in trazos:
        pts = [(x*SS, y*SS) for x, y in t]
        for (ax, ay), (bx, by) in zip(pts, pts[1:]):
            n = max(1, int(math.hypot(bx-ax, by-ay) / 3))
            for i in range(n+1):
                px, py = ax+(bx-ax)*i/n, ay+(by-ay)*i/n
                dr.ellipse((px-r, py-r, px+r, py+r), fill=255)
    a = im.resize((w, CH), Image.LANCZOS)
    out = Image.new("RGBA", (w, CH), COLOR + (0,)); out.putalpha(a); return out
for k, t in D.items(): dibuja(t, CW).save(f"{ls}/num_{k}.png")
dp = Image.new("L", (60*SS, CH*SS), 0); dr = ImageDraw.Draw(dp); r = 19*SS
for yy in (270, 690): dr.ellipse((30*SS-r, yy*SS-r, 30*SS+r, yy*SS+r), fill=255)
c = Image.new("RGBA", (60, CH), COLOR + (0,)); c.putalpha(dp.resize((60, CH), Image.LANCZOS)); c.save(f"{ls}/dospuntos.png")
# muestra de todas las cifras y vista previa
X = [95, 305, 510, 585, 795]; TOP = 300
mu = Image.new("RGBA", (CW*10, CH), (240, 235, 228, 255))
for n in range(10): mu.alpha_composite(Image.open(f"{ls}/num_{n}.png"), (n*CW, 0))
mu.convert("RGB").resize((CW*5, CH//2)).save(f"{d}/capas/muestra-cifras.jpg")
fondo = Image.open(f"{d}/capas/fondo.jpg").convert("RGBA"); suj = Image.open(f"{d}/capas/sujeto_1080x2400.png")
prev = fondo.copy()
for x, ch in zip(X, "14:50"):
    prev.alpha_composite(Image.open(f"{ls}/dospuntos.png" if ch == ":" else f"{ls}/num_{ch}.png"), (x, TOP))
ImageDraw.Draw(prev).text((540, 260), "jueves, 3 de diciembre", font=ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf", 54), anchor="ms", fill=(255, 255, 255, 230))
prev.alpha_composite(suj)
prev.convert("RGB").save(f"{d}/vista-previa.jpg", quality=92)
prev.convert("RGB").save(f"{d}/fuente/preview/preview_lockscreen_0.jpg", quality=92)
