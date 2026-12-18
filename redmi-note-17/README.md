# REDMI Note 17 (26012RN62Y): bloatware quitado por ADB

Móvil nuevo (HyperOS 3.0, Android 16), limpiado el 2026-12-18 desde la caja, con las mismas decisiones que en
el POCO C95 Pro (`poco-c95/bloatware.txt`: Game Center se conserva, Notas fuera) y además:

- 11 juegos de relleno, Temu, AliExpress, Prime Video, Amazon Music, CapCut, WPS Office (2) y Copilot.
- Teclado de Xiaomi (el teclado por defecto es Gboard), Mi Home, Limpiador de Xiaomi y Mi Mover.
- Se conservan: Enlace a Windows, Tiempo, Calculadora, Brújula, Grabador de pantalla, Escáner, Reloj,
  Grabadora, Calendario de Xiaomi, Galería y editor, y todo lo de Google que no está en la lista.

54 apps quitadas con `pm uninstall --user 0`. ShareMe, Notas y el teclado de Xiaomi dan `Failure [-1000]`
en HyperOS 3 (como en el POCO) y se desactivaron con `pm disable-user --user 0`.

`registro/` tiene las listas de apps de antes y `desinstaladas.txt` con el comando para recuperar cada una:

```powershell
.\poco-c95\platform-tools\adb.exe shell cmd package install-existing PAQUETE
```

```powershell
.\poco-c95\platform-tools\adb.exe shell pm enable PAQUETE
```

(la segunda, para las desactivadas).
