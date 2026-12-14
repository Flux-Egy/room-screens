# Room Screens PC Host (`شاشتك بالنظارة`)

Lightweight LAN-only desktop screen sender for Room Screens (sections 9.6 & 9.7, R-30, GT-9).

## Protocol (`room-screens-lan-mjpeg-v1`)

- **Network scope:** Binds strictly to the local LAN interface; no cloud relay and no internet exposure.
- **Pairing payload (QR JSON or manual `host:port:token`):**
  ```json
  {"v":1,"host":"192.168.1.42","port":48291,"token":"<one-time-hex>","proto":"room-screens-lan-mjpeg-v1"}
  ```
- **Video stream:** `GET /stream?token=<token>` — HTTP/1.1 `multipart/x-mixed-replace` JPEG stream.
- **Input return channel:** `POST /input?token=<token>` — JSON events (`{"type":"move"|"click","x":0..1,"y":0..1}` or `{"type":"text","text":"..."}`).

## Usage

Optional desktop packages for live screen capture and pointer forwarding:
```bash
pip install pillow pyautogui
```

Start the companion window (`شاشتك بالنظارة` with `متصل` status and `وقف` stop button):
```bash
python3 tools/pc-host/pc_host.py
```

Headless mode or loopback self-test:
```bash
python3 tools/pc-host/pc_host.py --headless
python3 tools/pc-host/pc_host.py --self-test
```

## License

Apache-2.0 (same as Room Screens).
