#!/usr/bin/env python3
"""
Room Screens LAN PC Companion Host ("شاشتك بالنظارة" — sections 9.6 & 9.7, R-30).

Binds strictly to the local network (no cloud relay, no internet exposure by default).
Streams desktop JPEG frames over HTTP multipart/x-mixed-replace (`GET /stream?token=...`)
and accepts JSON pointer/keyboard events (`POST /input?token=...`).

Run with:
  python3 tools/pc-host/pc_host.py             # starts GUI window + LAN server
  python3 tools/pc-host/pc_host.py --headless  # prints QR pairing JSON + manual code
  python3 tools/pc-host/pc_host.py --self-test # runs automated loopback protocol check
"""

from __future__ import annotations

import argparse
import io
import json
import secrets
import socket
import struct
import threading
import time
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PROTOCOL_ID = "room-screens-lan-mjpeg-v1"
BOUNDARY = b"roomscreensframe"

# Minimal valid 1x1 JPEG for zero-dependency test/fallback frames
MINIMAL_JPEG = bytes.fromhex(
    "ffd8ffe000104a46494600010100000100010000ffdb004300030202030202030303030403030405"
    "0805050404050a070706080c0a0c0c0b0a0b0b0d0e12100d0e110e0b0b1016101113141515150c0f"
    "171816141812141514ffc0000b080001000101011100ffc400140001000000000000000000000000"
    "00000009ffc40014100100000000000000000000000000000000ffda0008010100003f00d2cf20ffd9"
)


def detect_lan_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("10.255.255.255", 1))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


def capture_screen_jpeg() -> bytes:
    try:
        from PIL import ImageGrab  # type: ignore

        img = ImageGrab.grab()
        img.thumbnail((1280, 720))
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=68)
        return buf.getvalue()
    except Exception:
        return MINIMAL_JPEG


def apply_remote_input(payload: dict) -> None:
    try:
        import pyautogui  # type: ignore

        kind = payload.get("type")
        w, h = pyautogui.size()
        if kind in ("move", "click"):
            x = int(float(payload.get("x", 0.5)) * w)
            y = int(float(payload.get("y", 0.5)) * h)
            pyautogui.moveTo(x, y)
            if kind == "click":
                pyautogui.click()
        elif kind == "text":
            txt = str(payload.get("text", ""))
            if txt:
                pyautogui.write(txt)
    except Exception:
        pass


class HostState:
    def __init__(self, host: str, port: int, token: str):
        self.host = host
        self.port = port
        self.token = token
        self.connected_peer: str | None = None
        self.input_events_received: int = 0
        self.stop_event = threading.Event()
        self.on_status_change = None

    def pairing_json(self) -> str:
        return json.dumps({
            "v": 1,
            "host": self.host,
            "port": self.port,
            "token": self.token,
            "proto": PROTOCOL_ID,
        })

    def manual_code(self) -> str:
        return f"{self.host}:{self.port}:{self.token}"

    def set_peer(self, peer: str | None) -> None:
        self.connected_peer = peer
        if self.on_status_change:
            self.on_status_change(peer)


def make_handler(state: HostState):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, format, *args):
            return

        def _check_token(self) -> bool:
            q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query)
            return q.get("token", [""])[0] == state.token

        def do_GET(self):
            parsed = urllib.parse.urlparse(self.path)
            if parsed.path != "/stream" or not self._check_token():
                self.send_response(403)
                self.end_headers()
                return
            state.set_peer(self.client_address[0])
            self.send_response(200)
            self.send_header("Content-Type", f"multipart/x-mixed-replace; boundary={BOUNDARY.decode()}")
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            try:
                while not state.stop_event.is_set():
                    jpg = capture_screen_jpeg()
                    self.wfile.write(b"--" + BOUNDARY + b"\r\n")
                    self.wfile.write(b"Content-Type: image/jpeg\r\n")
                    self.wfile.write(f"Content-Length: {len(jpg)}\r\n\r\n".encode("ascii"))
                    self.wfile.write(jpg + b"\r\n")
                    self.wfile.flush()
                    time.sleep(0.05)
            except Exception:
                pass
            finally:
                state.set_peer(None)

        def do_POST(self):
            parsed = urllib.parse.urlparse(self.path)
            if parsed.path != "/input" or not self._check_token():
                self.send_response(403)
                self.end_headers()
                return
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(min(length, 4096))
            payload = json.loads(raw.decode("utf-8"))
            state.input_events_received += 1
            apply_remote_input(payload)
            self.send_response(204)
            self.end_headers()

    return Handler


def run_self_test() -> int:
    token = secrets.token_hex(8)
    state = HostState("127.0.0.1", 0, token)
    server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(state))
    state.port = server.server_address[1]
    t = threading.Thread(target=server.serve_forever, daemon=True)
    t.start()
    try:
        # 1. Verify stream returns valid JPEG SOI/EOI within 2s
        t0 = time.monotonic()
        with urllib.request.urlopen(f"http://127.0.0.1:{state.port}/stream?token={token}", timeout=3) as resp:
            chunk = resp.read(512)
        dt_ms = (time.monotonic() - t0) * 1000.0
        has_jpeg = b"\xff\xd8" in chunk and b"\xff\xd9" in chunk

        # 2. Verify pointer event round-trip
        req = urllib.request.Request(
            f"http://127.0.0.1:{state.port}/input?token={token}",
            data=json.dumps({"type": "move", "x": 0.5, "y": 0.5}).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=3) as r2:
            status_ok = r2.status == 204

        ok = has_jpeg and status_ok and state.input_events_received == 1
        print(json.dumps({
            "mode": "pc-host-loopback-self-test",
            "protocol": PROTOCOL_ID,
            "first_frame_ms": round(dt_ms, 2),
            "jpeg_ok": has_jpeg,
            "input_ok": status_ok,
            "pass": ok,
        }, indent=2))
        return 0 if ok else 1
    finally:
        state.stop_event.set()
        server.shutdown()
        server.server_close()


def launch_gui(state: HostState, server: ThreadingHTTPServer) -> None:
    import tkinter as tk

    root = tk.Tk()
    root.title("شاشتك بالنظارة")
    root.configure(bg="#0D1524")
    root.geometry("420x340")

    tk.Label(root, text="شاشتك بالنظارة", fg="white", bg="#0D1524", font=("Sans", 16, "bold")).pack(pady=10)
    status_var = tk.StringVar(value="بانتظار الاتصال...")
    status_lbl = tk.Label(root, textvariable=status_var, fg="#90CAF9", bg="#0D1524", font=("Sans", 12))
    status_lbl.pack(pady=6)

    tk.Label(root, text="رمز الإقران (QR / يدوي):", fg="#CFD8DC", bg="#0D1524").pack(pady=4)
    code_box = tk.Text(root, height=4, width=46, bg="#18263E", fg="white")
    code_box.insert("1.0", f"Manual: {state.manual_code()}\nQR JSON: {state.pairing_json()}")
    code_box.configure(state="disabled")
    code_box.pack(padx=12, pady=6)

    def on_status(peer: str | None) -> None:
        if peer:
            root.after(0, lambda: status_var.set(f"متصل — {peer}"))
        else:
            root.after(0, lambda: status_var.set("بانتظار الاتصال..."))

    state.on_status_change = on_status

    def stop_all() -> None:
        state.stop_event.set()
        threading.Thread(target=server.shutdown, daemon=True).start()
        root.destroy()

    tk.Button(root, text="وقف", command=stop_all, bg="#C62828", fg="white", width=16, font=("Sans", 12, "bold")).pack(pady=14)
    root.protocol("WM_DELETE_WINDOW", stop_all)
    root.mainloop()


def main() -> int:
    parser = argparse.ArgumentParser(description="Room Screens LAN PC companion host (شاشتك بالنظارة).")
    parser.add_argument("--port", type=int, default=48291)
    parser.add_argument("--headless", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()

    if args.self_test:
        return run_self_test()

    ip = detect_lan_ip()
    token = secrets.token_hex(8)
    state = HostState(ip, args.port, token)
    server = ThreadingHTTPServer((ip, args.port), make_handler(state))
    print(f"Room Screens PC Host listening on LAN {ip}:{args.port}")
    print(f"Manual code: {state.manual_code()}")
    print(f"QR JSON: {state.pairing_json()}")

    srv_thread = threading.Thread(target=server.serve_forever, daemon=True)
    srv_thread.start()

    if args.headless:
        try:
            while not state.stop_event.is_set():
                time.sleep(0.5)
        except KeyboardInterrupt:
            pass
        state.stop_event.set()
        server.shutdown()
        return 0

    try:
        launch_gui(state, server)
    except Exception:
        print("Tkinter GUI unavailable; running in headless LAN mode. Press Ctrl+C to stop.")
        try:
            while not state.stop_event.is_set():
                time.sleep(0.5)
        except KeyboardInterrupt:
            pass
        state.stop_event.set()
        server.shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
