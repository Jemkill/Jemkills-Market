#!/usr/bin/env python3
"""Centralita PC: contesta, cuelga y hace llamadas del móvil Android desde Windows.

Solo usa la biblioteca estándar de Python (3.9 o superior).
Atajos globales en Windows: Ctrl+Alt+A contestar, Ctrl+Alt+H colgar.
"""
import json
import os
import queue
import socket
import subprocess
import sys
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
DEFAULT_CONFIG = {"mode": "wifi", "host": "", "token": "", "adb_path": "adb"}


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
        flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
        try:
            r = subprocess.run([adb, "forward", f"tcp:{PORT}", f"tcp:{PORT}"],
                               capture_output=True, text=True, timeout=10, creationflags=flags)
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


class App:
    STATE_TEXT = {"IDLE": "Libre", "RINGING": "LLAMADA ENTRANTE", "OFFHOOK": "En llamada"}
    STATE_COLOR = {"IDLE": "#555555", "RINGING": "#c62828", "OFFHOOK": "#2e7d32"}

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
        self.last_beep = 0.0
        self.history = []  # solo en memoria: no se guarda nada en disco
        self._build()
        self.link = PhoneLink(self.cfg, self.events)
        if sys.platform == "win32":
            threading.Thread(target=hotkey_loop, args=(self.events,), daemon=True).start()
        self.root.after(20, self._poll)
        self.root.after(500, self._tick)

    # ---------- Interfaz ----------

    def _build(self):
        r = self.root
        r.title("Centralita PC")
        r.minsize(380, 520)
        main = ttk.Frame(r, padding=12)
        main.pack(fill="both", expand=True)

        conn = ttk.LabelFrame(main, text="Conexión con el móvil", padding=8)
        conn.pack(fill="x")
        self.mode_var = tk.StringVar(value=self.cfg.get("mode", "wifi"))
        ttk.Radiobutton(conn, text="WiFi", value="wifi", variable=self.mode_var).grid(row=0, column=0, sticky="w")
        ttk.Radiobutton(conn, text="USB (adb)", value="usb", variable=self.mode_var).grid(row=0, column=1, sticky="w")
        ttk.Label(conn, text="IP del móvil").grid(row=1, column=0, sticky="w", pady=2)
        self.host_var = tk.StringVar(value=self.cfg.get("host", ""))
        ttk.Entry(conn, textvariable=self.host_var, width=18).grid(row=1, column=1, sticky="ew")
        ttk.Label(conn, text="Token").grid(row=2, column=0, sticky="w", pady=2)
        self.token_var = tk.StringVar(value=self.cfg.get("token", ""))
        ttk.Entry(conn, textvariable=self.token_var, width=18, show="•").grid(row=2, column=1, sticky="ew")
        ttk.Button(conn, text="Conectar", command=self.connect).grid(row=1, column=2, rowspan=2, padx=(8, 0), sticky="ns")
        conn.columnconfigure(1, weight=1)

        self.status_var = tk.StringVar(value="Iniciando…")
        self.status_lbl = tk.Label(main, textvariable=self.status_var, anchor="w", fg="#888888")
        self.status_lbl.pack(fill="x", pady=(6, 0))
        self.info_var = tk.StringVar()
        tk.Label(main, textvariable=self.info_var, anchor="w", fg="#b26a00").pack(fill="x")

        call = ttk.Frame(main, padding=(0, 10))
        call.pack(fill="x")
        self.state_lbl = tk.Label(call, text="Libre", font=("Segoe UI", 16, "bold"), fg=self.STATE_COLOR["IDLE"])
        self.state_lbl.pack()
        self.number_var = tk.StringVar()
        tk.Label(call, textvariable=self.number_var, font=("Segoe UI", 20)).pack()
        self.name_var = tk.StringVar()
        tk.Label(call, textvariable=self.name_var, font=("Segoe UI", 12)).pack()
        self.timer_var = tk.StringVar()
        tk.Label(call, textvariable=self.timer_var, font=("Segoe UI", 12)).pack()

        btns = ttk.Frame(main)
        btns.pack(fill="x", pady=4)
        self.answer_btn = tk.Button(btns, text="Contestar\nCtrl+Alt+A", bg="#2e7d32", fg="white",
                                    activebackground="#1b5e20", font=("Segoe UI", 11, "bold"),
                                    height=2, command=self.answer)
        self.answer_btn.pack(side="left", fill="x", expand=True, padx=(0, 4))
        tk.Button(btns, text="Colgar\nCtrl+Alt+H", bg="#c62828", fg="white", activebackground="#8e0000",
                  font=("Segoe UI", 11, "bold"), height=2, command=self.hangup
                  ).pack(side="left", fill="x", expand=True, padx=(4, 0))

        dial = ttk.Frame(main)
        dial.pack(fill="x", pady=(10, 4))
        self.dial_var = tk.StringVar()
        entry = ttk.Entry(dial, textvariable=self.dial_var, font=("Segoe UI", 12))
        entry.pack(side="left", fill="x", expand=True)
        entry.bind("<Return>", lambda _e: self.dial())
        ttk.Button(dial, text="Llamar", command=self.dial).pack(side="left", padx=(6, 0))

        ttk.Label(main, text="Historial de esta sesión (doble clic para rellamar)").pack(anchor="w", pady=(8, 2))
        self.history_box = tk.Listbox(main, height=8, font=("Consolas", 10))
        self.history_box.pack(fill="both", expand=True)
        self.history_box.bind("<Double-Button-1>", self._redial)

        self._render()

    def _set_status(self, text, connected):
        self.status_var.set(text)
        self.status_lbl.config(fg="#2e7d32" if connected else "#888888")
        if not connected:
            self.info_var.set("")

    def _render(self):
        self.state_lbl.config(text=self.STATE_TEXT.get(self.state, self.state),
                              fg=self.STATE_COLOR.get(self.state, "#555555"))
        self.number_var.set(self.number if self.state != "IDLE" else "")
        self.name_var.set(self.name if self.state != "IDLE" else "")
        self.answer_btn.config(state="normal" if self.state == "RINGING" else "disabled")
        if self.state != "OFFHOOK":
            self.timer_var.set("")

    # ---------- Acciones ----------

    def connect(self):
        self.cfg.update(mode=self.mode_var.get(), host=self.host_var.get().strip(),
                        token=self.token_var.get().strip())
        save_config(self.cfg)
        self.link.reconnect()

    def _send(self, msg):
        if not self.link.send(msg):
            self.info_var.set("No hay conexión con el móvil")

    def answer(self):
        if self.state == "RINGING":
            self._send({"type": "answer"})

    def hangup(self):
        if self.state != "IDLE":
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
            self.call_start = time.time()
            if prev == "RINGING":
                self.answered = True
            else:
                self.incoming = False
            self.root.attributes("-topmost", False)
        elif st == "IDLE" and prev != "IDLE":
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
        self._beep()

    def _beep(self):
        self.last_beep = time.time()
        if winsound:
            winsound.MessageBeep(winsound.MB_ICONASTERISK)
        else:
            self.root.bell()

    def _add_history(self):
        if self.incoming:
            kind = "Entrante" if self.answered else "Perdida"
        else:
            kind = "Saliente"
        dur = fmt_duration(time.time() - self.call_start) if self.call_start else ""
        who = self.name or self.number or "Desconocido"
        label = f"{datetime.now():%H:%M}  {kind:<8}  {who}  {dur}"
        self.history.insert(0, (label, self.number))
        self.history_box.insert(0, label)
        if len(self.history) > 50:
            self.history.pop()
            self.history_box.delete(50)

    def _tick(self):
        if self.state == "OFFHOOK" and self.call_start:
            self.timer_var.set(fmt_duration(time.time() - self.call_start))
        elif self.state == "RINGING" and time.time() - self.last_beep > 2:
            self._beep()
        self.root.after(500, self._tick)


def main():
    if sys.platform == "win32":
        try:
            import ctypes
            ctypes.windll.shcore.SetProcessDpiAwareness(1)
        except Exception:
            pass
    root = tk.Tk()
    App(root)
    root.mainloop()


if __name__ == "__main__":
    main()
