# Architecture & Design Decisions

This log records every reconciled decision from the specification and every technical choice left open, along with exact library versions.

## 1. Toolchain & SDK Decisions

- **Build system**: Gradle 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.1.0, JDK 17.
- **SDK levels**: `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **Flat 2D UI toolkit**: Plain Android Views + Material Components (`com.google.android.material:material:1.12.0`) for all 2D screens (settings, capability report, viewer wizard, gates viewer) to keep APK size lean, startup fast on low-end Android 8.0+ devices, and avoid extra Compose runtime overhead alongside OpenGL ES 3.0.
- **Spatial renderer**: Native OpenGL ES 3.0 (`GLSurfaceView`, EGL context version 3) with `#version 300 es` shaders and a single `GL_TEXTURE_EXTERNAL_OES` camera texture shared across single-view and stereo passes.
- **Camera stack**: CameraX 1.4.1 (`camera-core`, `camera-camera2`, `camera-lifecycle`) with `Camera2Interop` for hardware metadata probing and single-session fan-out between `Preview` (`SurfaceTexture`) and `ImageAnalysis` (for hand tracking).
- **Local media**: AndroidX Media3 ExoPlayer 1.5.1.
- **Hand tracking (Phase 4)**: MediaPipe Tasks Vision `com.google.mediapipe:tasks-vision:0.10.21`, verified against the official Android HandLandmarker API (`HandLandmarkerOptions`, `BaseOptions`, `RunningMode.LIVE_STREAM`), bundled with the official Apache-2.0 `hand_landmarker.task` float16 model.
- **ARCore policy**: Optional runtime reflection probe only; never a hard build, manifest, camera, or hand-tracking dependency (`android.hardware.camera.ar` declared `required="false"`).
- **Remote PC LAN protocol (Phase 6)**: Standard HTTP/1.1 `multipart/x-mixed-replace` JPEG stream (`GET /stream?token=...`) paired with a JSON input return channel (`POST /input?token=...`), bound strictly to LAN with QR JSON and manual `host:port:token` fallback (`room-screens-lan-mjpeg-v1`). Chosen over bespoke binary RTP/WebRTC stacks so both the Android receiver (`content-remote`) and cross-platform Python host (`tools/pc-host/pc_host.py`) stay dependency-light, inspectable, and fully Apache-2.0.
- **Mirroring consent & tap-through (Phase 6)**: Uses Android 14+ `MediaProjectionConfig.createConfigForUserChoice()` so the user picks app-only or whole-screen capture per session, backed by `ScreenMirrorForegroundService` (`foregroundServiceType="mediaProjection"`). Optional tap-through uses a strictly scoped `AccessibilityService` (`canRetrieveWindowContent="false"`, single-tap `dispatchGesture` only, OFF by default).
- **CI runner**: Single GitHub Actions job on `ubuntu-latest` using the preinstalled Android SDK (`platforms;android-35`, `build-tools;35.0.0`) and Google's Maven Central mirror (`https://maven-central.storage-download.googleapis.com/maven2`) ahead of `mavenCentral()` to avoid shared-runner HTTP 429 rate limits. Runs `./gradlew clean assembleDebug`, `test`, `lint`, and all offline Python harnesses (`strings_guard.py`, `frame_diff.py`, `pose_replay.py`, `gesture_replay.py`, `thermal_log.py`, `pc-host/pc_host.py --self-test`, `gate_report.py`). No emulator CI job was added because headless software-GL Android emulators are slow and flaky on free runners and never count as real-device gate evidence (section 19.4 & 19.6).

## 2. Reconciled Specification Decisions (Section 4)

- **4.1 Environments**: Ten named scenes ship (E3 six as default set, E7 four as second set); black background is treated as a transition, not a scene.
- **4.2 Cubes puzzle levels**: 20 levels implemented; level grid shows 18 numbered and 2 locked slots; total count tagged CAPTIONED until verified on a device.
- **4.3 VR mode split**: Split into `R-28a` (stereo toggle produces two views, SHOWN) and `R-28b` (readable & comfortable in a named viewer, gate `GT-1`/`GT-14`).
- **4.4 Camera liveness**: One unified test — 60 s moving scene, max inter-frame gap <= 200 ms via `tools/frame_diff.py`.
- **4.5 Cursor visibility**: Always-available pointer, hidden only while a tracked hand actively provides a pointer (handoff behaviour marked DESIGNED, not observed).
- **4.6 Close control**: Red X toolbar control implemented and removes panel; state change tagged CLAIMED until verified on device.
- **4.7 Controller**: Full Bluetooth HID mapping implemented matching HUD prompts (`X`, `L1`/`R1`); controller input stays UNPROVEN until `GT-4` passes.
- **4.8 Keyboard layouts**: Both Arabic (SHOWN) and English (INFERRED) layouts ship.
- **4.9 Gallery source**: Uses Android Photo Picker / Storage Access Framework with no broad storage permission; source tagged CAPTIONED until device test.
- **4.10 Curvature rule**: Flat when angular width < 60 degrees; cylindrically curved (8–16 segments, configurable bend) at >= 60 degrees.
- **4.11 Anchor type**: Rotation anchoring on every device + always-available Recenter button; positional anchoring optional via ARCore only where supported & installed.
- **4.12 Heat**: No causal claim in code or docs; thermal governor + degrade ladder + `tools/thermal_log.py` ship; `GT-3` required.
- **4.13 Third-party web/game content**: Rendered honestly in WebView panels or launched via intent + user-consented `MediaProjection` mirror; playability is UNPROVEN per title (`GT-10` to `GT-12`).
