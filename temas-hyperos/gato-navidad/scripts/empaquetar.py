# Copia las capas a fuente/ y genera gato-navidad.mtz. Uso: python scripts/empaquetar.py <carpeta del tema>
import sys, os, shutil, zipfile
d = sys.argv[1]; f = os.path.join(d, "fuente")
shutil.copy(os.path.join(d, "capas", "fondo.jpg"), os.path.join(f, "lockstyle", "fondo.jpg"))
shutil.copy(os.path.join(d, "capas", "sujeto_1080x2400.png"), os.path.join(f, "lockstyle", "sujeto.png"))
shutil.copy(os.path.join(d, "capas", "fondo.jpg"), os.path.join(f, "wallpaper", "default_lock_wallpaper.jpg"))
tmp = os.path.join(f, "lockstyle.zip")
with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as z:
    for n in sorted(os.listdir(os.path.join(f, "lockstyle"))):
        z.write(os.path.join(f, "lockstyle", n), n)
with zipfile.ZipFile(os.path.join(d, "gato-navidad.mtz"), "w", zipfile.ZIP_DEFLATED) as z:
    z.write(os.path.join(f, "description.xml"), "description.xml")
    z.write(tmp, "lockstyle")
    for sub in ("wallpaper", "preview"):
        for n in os.listdir(os.path.join(f, sub)):
            z.write(os.path.join(f, sub, n), f"{sub}/{n}")
os.remove(tmp)
print("gato-navidad.mtz generado")
