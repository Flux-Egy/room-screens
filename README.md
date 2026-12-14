# Room Screens

Native Android (Kotlin + OpenGL ES 3.0) spatial panel viewer that composites floating panels over a live rear-camera room view (or selectable panorama environments), controllable by touch, head gaze + dwell, hand gestures, or Bluetooth HID gamepad, including a split-screen stereo mode for phone-holder VR viewers.

- **Repository:** https://github.com/Flux-Egy/room-screens
- **CI Workflow:** `Android build and tests` (`.github/workflows/android.yml`) — produces private workflow artifacts (`app-debug-apk`, `test-reports`, `lint-reports`, `harness-output`) on `main`.

## Build & Test

```bash
./gradlew clean assembleDebug
./gradlew test
./gradlew lint
./gradlew connectedAndroidTest   # only when a physical device/emulator is attached
```

Offline harnesses and guards:
```bash
python3 tools/strings_guard.py
python3 tools/frame_diff.py --self-test
python3 tools/gate_report.py --verify-against docs/GATES.md
```

## Proven vs. Unproven Status

**CI passing proves compilation and offline logic only — it does not pass any real-device gate.**
See [`docs/EVIDENCE.md`](docs/EVIDENCE.md) and [`docs/GATES.md`](docs/GATES.md) for the full evidence ledger and gate table. In particular, the three headline claims remain **UNPROVEN** until recorded on a named physical phone:
- `GT-1`: Hand control while the phone is inside a worn VR viewer with stereo enabled.
- `GT-2`: Positional panel anchoring while walking across a room.
- `GT-3`: Sustained thermal behaviour over 15 minutes with camera passthrough, hand tracking, and 3 live panels.

## Honest Platform Limits

- Android does **not** allow a normal app to embed another app's window inside a 3D scene. Third-party apps (including launchers or emulators such as Zalith Launcher 2 or Winlator) can only be shown as a **shared screen** via per-session `MediaProjection` consent or via LAN PC screen mirroring.
- Single rear-camera passthrough is **monoscopic**, not true stereo depth.
- DRM-protected video cannot be captured or rendered in screen mirrors and may render black in WebView; the app explains this instead of failing silently.
- Google OAuth inside WebView is blocked by Google (`disallowed_useragent`); the app opens OAuth flows in a Custom Tab.
- Android only (no iOS build, no backend, no analytics, no telemetry).
