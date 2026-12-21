#!/usr/bin/env python3
"""Centralita PC: contesta, cuelga y hace llamadas del móvil Android desde Windows.

Solo usa la biblioteca estándar de Python (3.9 o superior).
Atajos globales en Windows: Ctrl+Alt+A contestar, Ctrl+Alt+H colgar.
Al entrar una llamada suena un tono propio y la voz de Windows dice quién llama
(por la salida de sonido predeterminada, p. ej. los cascos).
"""
import json
import os
import queue
import socket
import subprocess
import sys
import tempfile
import threading
import time
import tkinter as tk
from datetime import datetime
from tkinter import ttk

try:
    import winsound
except ImportError:
    winsound = None

PORT = 8765
CONFIG_PATH = os.path.join(os.path.dirname(os.path.abspath(sys.argv[0])), "config.json")
DEFAULT_CONFIG = {"mode": "wifi", "host": "", "token": "", "adb_path": "adb", "ring": True, "speak": True}
NO_WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def load_config():
    cfg = dict(DEFAULT_CONFIG)
    try:
        with open(CONFIG_PATH, encoding="utf-8") as f:
            cfg.update(json.load(f))
    except (OSError, ValueError):
        pass
    return cfg


def save_config(cfg):
    try:
        with open(CONFIG_PATH, "w", encoding="utf-8") as f:
            json.dump(cfg, f, indent=2)
    except OSError:
        pass


class AuthError(Exception):
    pass


class PhoneLink:
    """Conexión TCP con el móvil. Se reconecta sola y manda un ping cada 5 s."""

    def __init__(self, cfg, events):
        self.cfg = cfg
        self.events = events
        self._sock = None
        self._lock = threading.Lock()
        self._wake = threading.Event()
        threading.Thread(target=self._run, daemon=True).start()
        threading.Thread(target=self._pinger, daemon=True).start()

    def reconnect(self):
        self._close()
        self._wake.set()

    def send(self, msg):
        data = (json.dumps(msg) + "\n").encode("utf-8")
        with self._lock:
            if self._sock is None:
                return False
            try:
                self._sock.sendall(data)
                return True
            except OSError:
                return False

    def _close(self):
        with self._lock:
            sock, self._sock = self._sock, None
        if sock:
            try:
                sock.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
            sock.close()

    def _run(self):
        while True:
            cfg = self.cfg
            if not cfg.get("token") or (cfg.get("mode") != "usb" and not cfg.get("host")):
                self.events.put(("status", "Introduce la IP y el token del móvil", False))
                self._wake.wait()
                self._wake.clear()
                continue
            wait = 2
            try:
                self._session()
                self.events.put(("status", "Conexión cerrada, reintentando…", False))
            except AuthError:
                self.events.put(("status", "Token incorrecto", False))
                wait = None  # espera a que el usuario lo corrija
            except Exception as e:  # red caída, móvil apagado, etc.
                self.events.put(("status", f"Sin conexión: {e}", False))
            self._close()
            self._wake.wait(wait)
            self._wake.clear()

    def _session(self):
        host = self.cfg.get("host", "").strip()
        if self.cfg.get("mode") == "usb":
            self._adb_forward()
            host = "127.0.0.1"
        self.events.put(("status", f"Conectando a {host}…", False))
        sock = socket.create_connection((host, PORT), timeout=5)
        sock.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        sock.settimeout(20)
        with self._lock:
            self._sock = sock
        self.send({"type": "auth", "token": self.cfg.get("token", "").strip()})
        for line in sock.makefile("r", encoding="utf-8", newline="\n"):
            line = line.strip()
            if not line:
                continue
            msg = json.loads(line)
            kind = msg.get("type")
            if kind == "auth_ok":
                self.events.put(("status", "Conectado", True))
            elif kind == "auth_fail":
                raise AuthError()
            elif kind != "pong":
                self.events.put(("msg", msg))

    def _adb_forward(self):
        adb = self.cfg.get("adb_path") or "adb"
        try:
            r = subprocess.run([adb, "forward", f"tcp:{PORT}", f"tcp:{PORT}"],
                               capture_output=True, text=True, timeout=10, creationflags=NO_WINDOW)
        except FileNotFoundError:
            raise RuntimeError("no se encuentra adb (instala platform-tools)")
        if r.returncode != 0:
            raise RuntimeError("adb: " + (r.stderr.strip() or "¿móvil conectado por USB?"))

    def _pinger(self):
        while True:
            time.sleep(5)
            self.send({"type": "ping"})


def hotkey_loop(events):
    """Atajos globales de Windows (funcionan aunque la ventana no esté activa)."""
    import ctypes
    import ctypes.wintypes as wt
    user32 = ctypes.windll.user32
    mods = 0x0001 | 0x0002 | 0x4000  # Alt + Ctrl, sin repetición
    keys = {1: ("answer", ord("A")), 2: ("hangup", ord("H"))}
    for hk_id, (_, vk) in keys.items():
        user32.RegisterHotKey(None, hk_id, mods, vk)
    msg = wt.MSG()
    while user32.GetMessageW(ctypes.byref(msg), None, 0, 0) != 0:
        if msg.message == 0x0312 and msg.wParam in keys:  # WM_HOTKEY
            events.put(("hotkey", keys[msg.wParam][0]))


def fmt_duration(seconds):
    m, s = divmod(int(seconds), 60)
    return f"{m:02d}:{s:02d}"


# ---------- Aviso sonoro ----------

PS_SPEAK = r"""
Add-Type -AssemblyName System.Speech
$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
$v = $s.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -like 'es*' } | Select-Object -First 1
if ($v) { $s.SelectVoice($v.VoiceInfo.Name) }
[Console]::Out.WriteLine('listo')
[Console]::Out.Flush()
$s.Speak($env:CENTRALITA_TEXTO)
"""


def write_ringtone(path, rate=22050):
    """Crea el tono de llamada: tres notas subiendo y una pausa (se repite en bucle)."""
    import math
    import struct
    import wave

    def tone(freq, secs):
        n, fade = int(rate * secs), int(rate * 0.01)
        out = []
        for i in range(n):
            env = min(1.0, i / fade, (n - i) / fade)
            t = 2 * math.pi * freq * i / rate
            out.append(int(32767 * 0.3 * env * (math.sin(t) + 0.4 * math.sin(2 * t)) / 1.4))
        return out

    def silence(secs):
        return [0] * int(rate * secs)

    samples = (tone(880, 0.12) + silence(0.06) + tone(1175, 0.12) + silence(0.06)
               + tone(1568, 0.22) + silence(1.2))
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(struct.pack(f"<{len(samples)}h", *samples))


def caller_text(name, number):
    if name:
        return f"Llamada de {name}"
    digits = [c for c in number if c.isdigit()]
    if digits:
        return "Llamada del " + " ".join(digits)
    return "Llamada entrante"


class Ringer:
    """Tono de llamada en bucle y voz de Windows que dice quién llama."""

    def __init__(self):
        self.path = os.path.join(tempfile.gettempdir(), "centralita_tono.wav")
        try:
            write_ringtone(self.path)
        except OSError:
            self.path = None
        self._active = False
        self._speech = None

    def _play(self, loop):
        if not (winsound and self.path):
            return
        flags = winsound.SND_FILENAME | winsound.SND_ASYNC | (winsound.SND_LOOP if loop else 0)
        try:
            winsound.PlaySound(self.path, flags)
        except RuntimeError:
            pass

    def _silence(self):
        if winsound:
            try:
                winsound.PlaySound(None, 0)
            except RuntimeError:
                pass

    def start(self, ring):
        self._active = True
        if ring:
            self._play(loop=True)

    def stop(self):
        self._active = False
        self._silence()
        p, self._speech = self._speech, None
        if p and p.poll() is None:
            p.kill()

    def announce(self, text, ring, test=False):
        """Calla el tono mientras habla la voz y luego lo retoma si sigue sonando la llamada."""
        if sys.platform != "win32":
            return

        def run():
            env = dict(os.environ, CENTRALITA_TEXTO=text)
            try:
                p = subprocess.Popen(["powershell", "-NoProfile", "-NonInteractive", "-Command", PS_SPEAK],
                                     stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True,
                                     env=env, creationflags=NO_WINDOW)
            except OSError:
                return
            self._speech = p
            p.stdout.readline()  # la voz ya está cargada
            if not (self._active or test):
                p.kill()
                return
            self._silence()
            p.wait()
            if self._active and ring:
                self._play(loop=True)

        threading.Thread(target=run, daemon=True).start()

    def test(self, ring, speak):
        if ring:
            self._play(loop=False)
        if speak:
            threading.Timer(2.0 if ring else 0, lambda: self.announce("Llamada de prueba", False, test=True)).start()


# ---------- Ventana (modo oscuro) ----------

BG = "#0f1115"
CARD = "#1a1d23"
FIELD = "#252a32"
TEXT = "#e8eaed"
MUTED = "#8a93a0"
GREEN = "#2e9d4f"
GREEN_H = "#38b65c"
GREEN_T = "#4cd07d"
RED = "#d64545"
RED_H = "#e85a5a"
BLUE = "#3d7eea"
BLUE_H = "#5590f0"
AMBER = "#f0b429"
RING_BG = "#3a1a1e"
DISABLED = "#2a2f38"
FONT = "Segoe UI"


def dark_title_bar(root):
    """Barra de título oscura en Windows 10/11."""
    if sys.platform != "win32":
        return
    try:
        import ctypes
        root.update_idletasks()
        hwnd = ctypes.windll.user32.GetParent(root.winfo_id())
        value = ctypes.c_int(1)
        for attr in (20, 19):
            if ctypes.windll.dwmapi.DwmSetWindowAttribute(hwnd, attr, ctypes.byref(value), ctypes.sizeof(value)) == 0:
                break
    except Exception:
        pass


def flat_button(parent, text, color, hover, command, **kw):
    b = tk.Button(parent, text=text, bg=color, fg="white", activebackground=hover, activeforeground="white",
                  disabledforeground="#5b6370", relief="flat", bd=0, highlightthickness=0, cursor="hand2",
                  command=command, **kw)
    b.colors = (color, hover)
    b.bind("<Enter>", lambda _e: b.cget("state") != "disabled" and b.config(bg=b.colors[1]))
    b.bind("<Leave>", lambda _e: b.config(bg=b.colors[0] if b.cget("state") != "disabled" else DISABLED))
    return b


def set_enabled(button, on):
    button.config(state="normal" if on else "disabled", bg=button.colors[0] if on else DISABLED,
                  cursor="hand2" if on else "arrow")


def field(parent, var, **kw):
    return tk.Entry(parent, textvariable=var, bg=FIELD, fg=TEXT, insertbackground=TEXT, relief="flat",
                    highlightthickness=1, highlightbackground=FIELD, highlightcolor=BLUE,
                    font=(FONT, 11), **kw)


def check(parent, text, var):
    return tk.Checkbutton(parent, text=text, variable=var, bg=BG, fg=TEXT, selectcolor=FIELD,
                          activebackground=BG, activeforeground=TEXT, font=(FONT, 10), bd=0,
                          highlightthickness=0, cursor="hand2")


class App:
    STATE_TEXT = {"IDLE": "LIBRE", "RINGING": "LLAMADA ENTRANTE", "OFFHOOK": "EN LLAMADA"}
    STATE_COLOR = {"IDLE": MUTED, "RINGING": RED_H, "OFFHOOK": GREEN_T}

    def __init__(self, root):
        self.root = root
        self.cfg = load_config()
        self.events = queue.Queue()
        self.state = "IDLE"
        self.number = ""
        self.name = ""
        self.incoming = False
        self.answered = False
        self.call_start = None
        self.pulse = False
        self.history = []  # solo en memoria: no se guarda nada en disco
        self.ringer = Ringer()
        self._build()
        self.link = PhoneLink(self.cfg, self.events)
        if sys.platform == "win32":
            threading.Thread(target=hotkey_loop, args=(self.events,), daemon=True).start()
        self.root.protocol("WM_DELETE_WINDOW", self._quit)
        self.root.after(20, self._poll)
        self.root.after(500, self._tick)

    # ---------- Interfaz ----------

    def _build(self):
        r = self.root
        r.title("Centralita PC")
        r.configure(bg=BG)
        r.geometry("430x700")
        r.minsize(400, 600)
        main = tk.Frame(r, bg=BG, padx=16, pady=14)
        main.pack(fill="both", expand=True)

        # Cabecera: título, estado de la conexión y botón de ajustes
        self.header = tk.Frame(main, bg=BG)
        self.header.pack(fill="x")
        tk.Label(self.header, text="Centralita", bg=BG, fg=TEXT, font=(FONT, 18, "bold")).pack(side="left")
        flat_button(self.header, "⚙", BG, FIELD, self._toggle_conn, font=(FONT, 13), width=3
                    ).pack(side="right")
        self.status_var = tk.StringVar(value="● Iniciando…")
        self.status_lbl = tk.Label(self.header, textvariable=self.status_var, bg=BG, fg=MUTED, font=(FONT, 10))
        self.status_lbl.pack(side="right", padx=(0, 6))

        self.info_var = tk.StringVar()
        tk.Label(main, textvariable=self.info_var, bg=BG, fg=AMBER, anchor="w", font=(FONT, 10)
                 ).pack(fill="x", pady=(2, 0))

        # Conexión (se esconde con ⚙)
        self.conn = tk.Frame(main, bg=CARD, padx=14, pady=12)
        self.mode_var = tk.StringVar(value=self.cfg.get("mode", "wifi"))
        modes = tk.Frame(self.conn, bg=CARD)
        modes.grid(row=0, column=0, columnspan=3, sticky="w", pady=(0, 6))
        for text, value in (("WiFi", "wifi"), ("USB (adb)", "usb")):
            tk.Radiobutton(modes, text=text, value=value, variable=self.mode_var, bg=CARD, fg=TEXT,
                           selectcolor=FIELD, activebackground=CARD, activeforeground=TEXT, font=(FONT, 10),
                           bd=0, highlightthickness=0, cursor="hand2").pack(side="left", padx=(0, 14))
        tk.Label(self.conn, text="IP del móvil", bg=CARD, fg=MUTED, font=(FONT, 10)).grid(row=1, column=0, sticky="w")
        self.host_var = tk.StringVar(value=self.cfg.get("host", ""))
        field(self.conn, self.host_var, width=16).grid(row=1, column=1, sticky="ew", pady=3, ipady=3)
        tk.Label(self.conn, text="Token", bg=CARD, fg=MUTED, font=(FONT, 10)).grid(row=2, column=0, sticky="w")
        self.token_var = tk.StringVar(value=self.cfg.get("token", ""))
        field(self.conn, self.token_var, width=16, show="•").grid(row=2, column=1, sticky="ew", pady=3, ipady=3)
        flat_button(self.conn, "Conectar", BLUE, BLUE_H, self.connect, font=(FONT, 10, "bold"), padx=12
                    ).grid(row=1, column=2, rowspan=2, sticky="ns", padx=(10, 0), pady=3)
        self.conn.columnconfigure(1, weight=1)
        self.conn_visible = False
        if not self.cfg.get("token") or (self.cfg.get("mode") != "usb" and not self.cfg.get("host")):
            self._toggle_conn()

        # Tarjeta de la llamada
        self.call = tk.Frame(main, bg=CARD, padx=16, pady=18)
        self.call.pack(fill="x", pady=(10, 0))
        self.state_lbl = tk.Label(self.call, font=(FONT, 10, "bold"))
        self.state_lbl.pack()
        self.who_var = tk.StringVar()
        self.who_lbl = tk.Label(self.call, textvariable=self.who_var, font=(FONT, 22, "bold"), wraplength=360)
        self.who_lbl.pack(pady=(6, 0))
        self.sub_var = tk.StringVar()
        self.sub_lbl = tk.Label(self.call, textvariable=self.sub_var, font=(FONT, 12))
        self.sub_lbl.pack()
        self.timer_var = tk.StringVar()
        self.timer_lbl = tk.Label(self.call, textvariable=self.timer_var, font=(FONT, 20))
        self.timer_lbl.pack()

        # Contestar y colgar
        btns = tk.Frame(main, bg=BG)
        btns.pack(fill="x", pady=(10, 0))
        self.answer_btn = flat_button(btns, "Contestar\nCtrl+Alt+A", GREEN, GREEN_H, self.answer,
                                      font=(FONT, 12, "bold"), height=2)
        self.answer_btn.pack(side="left", fill="x", expand=True, padx=(0, 5))
        self.hangup_btn = flat_button(btns, "Colgar\nCtrl+Alt+H", RED, RED_H, self.hangup,
                                      font=(FONT, 12, "bold"), height=2)
        self.hangup_btn.pack(side="left", fill="x", expand=True, padx=(5, 0))

        # Aviso sonoro
        opts = tk.Frame(main, bg=BG)
        opts.pack(fill="x", pady=(8, 0))
        self.ring_var = tk.BooleanVar(value=self.cfg.get("ring", True))
        self.speak_var = tk.BooleanVar(value=self.cfg.get("speak", True))
        check(opts, "Tono de llamada", self.ring_var).pack(side="left")
        check(opts, "Decir quién llama", self.speak_var).pack(side="left", padx=(10, 0))
        self.ring_var.trace_add("write", lambda *_: self._save_sound())
        self.speak_var.trace_add("write", lambda *_: self._save_sound())
        flat_button(opts, "Probar", FIELD, DISABLED, self._test_sound, font=(FONT, 9), padx=8
                    ).pack(side="right")

        # Marcar
        dial = tk.Frame(main, bg=BG)
        dial.pack(fill="x", pady=(12, 0))
        self.dial_var = tk.StringVar()
        entry = field(dial, self.dial_var)
        entry.config(font=(FONT, 13))
        entry.pack(side="left", fill="x", expand=True, ipady=5)
        entry.bind("<Return>", lambda _e: self.dial())
        flat_button(dial, "Llamar", BLUE, BLUE_H, self.dial, font=(FONT, 10, "bold"), padx=14
                    ).pack(side="left", fill="y", padx=(8, 0))

        # Historial
        tk.Label(main, text="Historial de esta sesión · doble clic para rellamar", bg=BG, fg=MUTED,
                 font=(FONT, 9), anchor="w").pack(fill="x", pady=(14, 4))
        self.history_box = tk.Listbox(main, height=8, font=("Consolas", 10), bg=CARD, fg=TEXT,
                                      selectbackground=BLUE, selectforeground="white", relief="flat",
                                      bd=0, highlightthickness=0, activestyle="none")
        self.history_box.pack(fill="both", expand=True)
        self.history_box.bind("<Double-Button-1>", self._redial)

        self._render()

    def _toggle_conn(self):
        if self.conn_visible:
            self.conn.pack_forget()
        else:
            self.conn.pack(fill="x", pady=(8, 0), after=self.header)
        self.conn_visible = not self.conn_visible

    def _card_bg(self, color):
        for w in (self.call, self.state_lbl, self.who_lbl, self.sub_lbl, self.timer_lbl):
            w.config(bg=color)

    def _set_status(self, text, connected):
        self.status_var.set("● " + text)
        color = GREEN_T if connected else (AMBER if text == "Token incorrecto" else MUTED)
        self.status_lbl.config(fg=color)
        if not connected:
            self.info_var.set("")

    def _render(self):
        st = self.state
        self.state_lbl.config(text=self.STATE_TEXT.get(st, st), fg=self.STATE_COLOR.get(st, MUTED))
        if st == "IDLE":
            self.who_var.set("Sin llamadas")
            self.sub_var.set("")
            self.who_lbl.config(fg=MUTED)
        else:
            self.who_var.set(self.name or self.number or "Número oculto")
            self.sub_var.set(self.number if self.name else "")
            self.who_lbl.config(fg=TEXT)
        self.sub_lbl.config(fg=MUTED)
        self.timer_lbl.config(fg=GREEN_T)
        if st != "OFFHOOK":
            self.timer_var.set("")
        if st != "RINGING":
            self._card_bg(CARD)
        set_enabled(self.answer_btn, st == "RINGING")
        set_enabled(self.hangup_btn, st != "IDLE")

    # ---------- Acciones ----------

    def connect(self):
        self.cfg.update(mode=self.mode_var.get(), host=self.host_var.get().strip(),
                        token=self.token_var.get().strip())
        save_config(self.cfg)
        self.link.reconnect()

    def _save_sound(self):
        self.cfg.update(ring=self.ring_var.get(), speak=self.speak_var.get())
        save_config(self.cfg)

    def _test_sound(self):
        self.ringer.test(self.ring_var.get(), self.speak_var.get())

    def _send(self, msg):
        if not self.link.send(msg):
            self.info_var.set("No hay conexión con el móvil")

    def answer(self):
        if self.state == "RINGING":
            self.ringer.stop()
            self._send({"type": "answer"})

    def hangup(self):
        if self.state != "IDLE":
            self.ringer.stop()
            self._send({"type": "hangup"})

    def dial(self):
        number = "".join(c for c in self.dial_var.get() if c.isdigit() or c in "+*#")
        if number:
            self._send({"type": "dial", "number": number})

    def _redial(self, _event):
        sel = self.history_box.curselection()
        if sel and self.history[sel[0]][1]:
            self.dial_var.set(self.history[sel[0]][1])
            self.dial()

    def _quit(self):
        self.ringer.stop()
        self.root.destroy()

    # ---------- Eventos ----------

    def _poll(self):
        try:
            while True:
                ev = self.events.get_nowait()
                if ev[0] == "status":
                    self._set_status(ev[1], ev[2])
                elif ev[0] == "msg":
                    self._on_msg(ev[1])
                elif ev[0] == "hotkey":
                    (self.answer if ev[1] == "answer" else self.hangup)()
        except queue.Empty:
            pass
        self.root.after(20, self._poll)

    def _on_msg(self, msg):
        kind = msg.get("type")
        if kind == "state":
            self._on_state(msg)
        elif kind == "error":
            self.info_var.set("Móvil: " + msg.get("message", ""))

    def _on_state(self, msg):
        st = msg.get("state", "IDLE")
        prev = self.state
        if msg.get("number"):
            self.number = msg["number"]
        if msg.get("name"):
            self.name = msg["name"]
        if st == "RINGING" and prev != "RINGING":
            self.incoming, self.answered = True, False
            self.info_var.set("")
            self._alert()
        elif st == "OFFHOOK" and prev != "OFFHOOK":
            self.ringer.stop()
            self.call_start = time.time()
            if prev == "RINGING":
                self.answered = True
            else:
                self.incoming = False
            self.root.attributes("-topmost", False)
        elif st == "IDLE" and prev != "IDLE":
            self.ringer.stop()
            self._add_history()
            self.call_start = None
            self.number = self.name = ""
            self.root.attributes("-topmost", False)
        self.state = st
        self._render()

    def _alert(self):
        self.root.deiconify()
        self.root.attributes("-topmost", True)
        self.root.lift()
        self.root.focus_force()
        ring, speak = self.ring_var.get(), self.speak_var.get()
        self.ringer.start(ring)
        if speak:
            # El número suele llegar en un segundo aviso del móvil: esperamos un poco antes de hablar.
            self.root.after(700, self._announce)
        elif not (ring and winsound):
            self.root.bell()

    def _announce(self):
        if self.state == "RINGING":
            self.ringer.announce(caller_text(self.name, self.number), self.ring_var.get())

    def _add_history(self):
        if self.incoming:
            kind = "Entrante" if self.answered else "Perdida"
        else:
            kind = "Saliente"
        icon = {"Entrante": "↙", "Perdida": "✖", "Saliente": "↗"}[kind]
        dur = fmt_duration(time.time() - self.call_start) if self.call_start else ""
        who = self.name or self.number or "Desconocido"
        label = f" {datetime.now():%H:%M}  {icon} {kind:<8}  {who}  {dur}"
        self.history.insert(0, (label, self.number))
        self.history_box.insert(0, label)
        self.history_box.itemconfig(0, fg=RED_H if kind == "Perdida" else TEXT)
        if len(self.history) > 50:
            self.history.pop()
            self.history_box.delete(50)

    def _tick(self):
        if self.state == "OFFHOOK" and self.call_start:
            self.timer_var.set(fmt_duration(time.time() - self.call_start))
        elif self.state == "RINGING":
            self.pulse = not self.pulse
            self._card_bg(RING_BG if self.pulse else CARD)
        self.root.after(500, self._tick)


def main():
    if sys.platform == "win32":
        try:
            import ctypes
            ctypes.windll.shcore.SetProcessDpiAwareness(1)
        except Exception:
            pass
    root = tk.Tk()
    try:
        root.iconbitmap(os.path.join(os.path.dirname(os.path.abspath(__file__)), "centralita.ico"))
    except tk.TclError:
        pass
    App(root)
    dark_title_bar(root)
    root.mainloop()


if __name__ == "__main__":
    main()
