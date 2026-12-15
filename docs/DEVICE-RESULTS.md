# Real-Device Test Results

Device rows below record only verified measurements collected directly on physical Android hardware. CI runs compile the APK and execute offline JVM/Python harnesses only; CI never fills device result rows (sections 13.4 & 19.6). Worn-headset verification gates (`GT-1` through `GT-14`) remain **FAIL (unmeasured)** in [`docs/GATES.md`](GATES.md) until each gate's full physical test procedure in [`docs/TEST-PLAN.md`](TEST-PLAN.md) is completed.

| Device Model | Android Version | Build Commit SHA | Avg FPS (Single / Stereo) | Battery Drain (/ 10 min) | 15-Min Thermal Summary | Gates Attempted | Evidence Folder / External Capture Note |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Xiaomi REDMI Turbo 4 Pro (`25053RT47C`, `arm64-v8a`, `Adreno (TM) 825`, `2772x1280` / `1280x2772`) | Android 16 (API 36) | `ae70840` (`v1.1.0-fidelity`, CI run `49519497713`) | Camera target `[60,60]` fps (single-view handheld verified; stereo FPS unmeasured) | *(unmeasured — no 10-min drain run)* | *(unmeasured — no 15-min GT-3 soak; spot check during active device use showed `MODERATE` thermal / `46.1°C` battery while charging)* | Handheld smoke, 3D WebView/Cubes/CC0 360° sky-sphere visual QA, direct-surface camera latency (`GT-1`..`GT-14` unmeasured) | [`evidence/2026-12-15-redmi-turbo-4-pro/`](../evidence/2026-12-15-redmi-turbo-4-pro/) |

## Measured Telemetry Summary (`2026-12-15`, REDMI Turbo 4 Pro, commit `ae70840`)

- **GPU / OpenGL ES:** `Adreno (TM) 825`, `OpenGL ES 3.2 V@0800` (ES 3.0 available), max texture size `16384`.
- **Rear Camera:** 1 rear camera, focal length `4.94 mm`, FOV `67.1° × 52.9°`, `direct_surface` passthrough mode active.
- **Direct-Surface Camera Pipeline Latency (`RoomScreensLatency`):**
  - Steady-state logcat windows (`n=150..300`, `fps=[60,60]`): `p50 = 79.9–101.5 ms`, `p95 = 89.7–151.5 ms` (initial cold-start bursts `p95 = 177–391 ms`).
  - In-app Capability Report snapshot (`08_capability_report_portrait.png`, `n=45`): `p50 = 86.7 ms`, `p95 = 174.9 ms`.
- **Sensors & Optional Capabilities:** Rotation Vector and Gyroscope present; optional ARCore not bundled (rotation-anchored 3DoF active); MediaPipe `hand_landmarker.task` bundled and hand-tracking toggle verified live without crash (worn-headset `GT-1` pinch recognition remains unmeasured).
- **Zero Crashes / Zero GL Errors:** `AndroidRuntime:E` and `SpatialRenderer:E` empty across all captured runs.
- **Unmeasured / Deferred Items:**
  - `GT-1` (worn-viewer stereo hand pinch), `GT-2` (50 cm walking drift), `GT-3` (15-min thermal soak), `GT-4`..`GT-14` were **not** executed and remain `FAIL (unmeasured)` in [`docs/GATES.md`](GATES.md).
  - Standalone clean captures of Launcher, Environments Picker, Curved Cinema 76°, and Viewer Setup Wizard were deferred during the second pass because the device owner was actively using the phone; those screens remain installed in `com.roomscreens.app` (`ae70840`) for interactive inspection.
