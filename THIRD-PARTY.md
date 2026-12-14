# Third-Party Dependencies and Licenses

All libraries bundled into Room Screens use permissive open-source licenses (Apache-2.0, BSD, MIT, or JSON). No GPL code is copied, linked, or vendored into this application.

| Library / Artifact | Version | License | Usage |
| --- | --- | --- | --- |
| Kotlin Standard Library & Coroutines | 2.1.0 / 1.9.0 | Apache-2.0 | Application & module runtime |
| AndroidX Core / AppCompat / Activity / Lifecycle | 1.15.0 / 1.7.0 / 1.10.0 / 2.8.7 | Apache-2.0 | Android framework compatibility |
| Material Components for Android | 1.12.0 | Apache-2.0 | Flat 2D screens & dialogs |
| AndroidX CameraX (`camera-core`, `camera2`, `lifecycle`) | 1.4.1 | Apache-2.0 | Rear camera passthrough & frame bus |
| AndroidX Media3 (`media3-exoplayer`, `media3-ui`) | 1.5.1 | Apache-2.0 | Local video/audio playback panel |
| AndroidX Browser & WebKit | 1.8.0 / 1.12.1 | Apache-2.0 | Custom Tabs OAuth fallback & WebView utilities |
| ZXing Core (`com.google.zxing:core`) | 3.5.3 | Apache-2.0 | QR code parsing & generation |
| MediaPipe Tasks Vision (`com.google.mediapipe:tasks-vision`) + `hand_landmarker.task` | 0.10.21 / float16 v1 | Apache-2.0 | On-device hand landmark inference |
| `org.json:json` | 20240303 | JSON License (permissive) | Pure-JVM persistence & replay harness JSON |
| JUnit 4 / AndroidX Test / Espresso | 4.13.2 / 1.2.1 / 3.6.1 | EPL-1.0 / Apache-2.0 | Unit & instrumented tests (test scope only) |

External third-party apps (such as Zalith Launcher 2 — GPL-3.0 with Section 7 terms — or Winlator) are **never** bundled, statically linked, or vendored; if the user installs them separately, Room Screens interacts with them strictly through standard Android launch intents and user-consented screen mirroring (`MediaProjection`).
