# Room Screens Architecture

## 1. Module Map (15 Modules)

| Module | Type | Responsibility |
| --- | --- | --- |
| `:app` | Android Application | `MainActivity`, permissions + rationale dialogs, Launcher overlay, Arabic/English keyboard, panel chrome, `CapabilityReportActivity`, `ViewerSetupWizardActivity`, dependency wiring. |
| `:core-spatial` | Pure Kotlin JVM | `SceneGraph`, `PanelRecord`, `SphericalPose`, curvature rules, `DwellStateMachine` (with 0.3° jitter guard), `InputArbitrator`, `HandGestureEngine` (G-01..G-06), `ViewerProfile` & Cardboard QR parser, `LayoutPersistence` (with v0->v1 migration). |
| `:render-gl` | Android Library | Single-context OpenGL ES 3.0 renderer (`SpatialRenderer`, `SpatialGlSurfaceView`): external OES camera background, seamless equirectangular panorama sphere, curved/flat panel meshes, high-contrast centre cursor with pie dwell fill, side-by-side stereo pass. |
| `:input-camera` | Android Library | CameraX + Camera2 interop (`CameraPassthroughSource`) fanning one rear-camera session into both the GL `SurfaceTexture` and optional `ImageAnalysis` for hand tracking without double-copying the preview texture. |
| `:input-hand` | Android Library | MediaPipe Tasks Vision `HandLandmarker` (`0.10.21`) in `LIVE_STREAM` mode, Hz throttling from `ThermalGovernor`, GPU->CPU fallback, rolling 100-frame inference timing. |
| `:input-gaze` | Android Library | `HeadPoseSensor` using platform-fused `TYPE_ROTATION_VECTOR` / `TYPE_GAME_ROTATION_VECTOR` with horizon lock and graceful touch-look fallback. |
| `:input-pad` | Android Library | Standard Android Bluetooth HID `GamepadController` (remappable confirm/back, sticks, triggers, L1/R1, Start; zero vendor SDK). |
| `:content-web` | Android Library | Isolated per-panel `WebPanelController` (per-panel `WebViewClient`, honest user agent, Custom Tabs OAuth fallback, DRM notice, render-process crash isolation). |
| `:content-media` | Android Library | Media3 ExoPlayer (`MediaPanelController`), speed/mute/seek/maximise-in-forward-view, Android Photo Picker / SAF URIs with no broad storage permission. |
| `:content-mirror` | Android Library | `MirrorSessionController`, `ScreenMirrorForegroundService` (`mediaProjection`), Android 14+ `MediaProjectionConfig`, optional opt-in `MirrorTapAccessibilityService` (single-tap `dispatchGesture` only, `canRetrieveWindowContent=false`), `ExternalAppLauncher` for Zalith Launcher 2 & Winlator. |
| `:content-remote` | Android Library | `RemotePcClient` LAN-only MJPEG + JSON input receiver with QR / manual `host:port:token` pairing and permanent `SHARED SCREEN` label. |
| `:environments` | Android Library | All 10 named `EnvironmentScene` entries (E3 default 6 + E7 extended 4), `ProceduralPanoramaGenerator`, and `AmbientAudioController` (ducking + stop-on-switch). |
| `:games` | Android Library | Playable pure-Kotlin logic for `BackroomsGame`, `CubesPuzzleGame` (20 levels), and `IslandDefenseGame`. |
| `:capability` | Android Library | Live `CapabilityProber` (including optional reflection-only ARCore check) and `ThermalGovernor` 8-rung degrade ladder. |
| `:test-harness` | Pure Kotlin JVM | `PoseReplayHarness`, `GestureReplayHarness`, and synthesised JSONL sequences for CI replay testing. |

## 2. Camera Frame Data Flow (Sensor to Two Eyes)

```
Rear Camera Sensor (CameraX + Camera2 Interop, single session)
  ├── Preview UseCase ──▶ GL SurfaceTexture (GL_TEXTURE_EXTERNAL_OES, 1 texture ID)
  │                         ├── Flat Mode:   1 render pass (full viewport)
  │                         └── Stereo Mode: Left Eye (0..W/2, -halfIPD, shiftU - 0.015)
  │                                          Right Eye (W/2..W, +halfIPD, shiftU + 0.015)
  │                                          [Same OES texture sampled once per eye —
  │                                           labelled "Monoscopic passthrough"]
  └── ImageAnalysis UseCase (only when Hand Tracking ON; STRATEGY_KEEP_ONLY_LATEST)
        └── Single background analysis thread (throttled to 30 / 15 / 10 Hz by ThermalGovernor)
              └── MediaPipe HandLandmarker LIVE_STREAM ──▶ 21 Landmarks
                    └── HandGestureEngine ──▶ SceneGraph & InputArbitrator
```

## 3. Input Arbitration Priority

```
  [1. Explicit Touch]  (highest priority, 2.0 s hold)
          │
          ▼  (when inactive)
  [2. Active Hand Gesture]  (1.5 s hold; hides centre cursor while active)
          │
          ▼  (when hand absent >= 1.5 s)
  [3. Gamepad Focus]  (3.0 s hold)
          │
          ▼  (default always-available path)
  [4. Head Gaze + Dwell]  (centre cursor visible; single logical ray for both stereo eyes)
```

## 4. Threading Model

- **Main (UI) thread:** Activity lifecycle, flat 2D dialogs/overlays, WebView/ExoPlayer views, 30 Hz gaze/HUD tick, and thermal polling every 2 s. Never blocks on hand inference or network I/O.
- **GL render thread (`GLSurfaceView`):** Owns the single EGL/OpenGL ES 3.0 context, updates the OES camera texture, uploads pending panel/panorama bitmaps, renders single or dual eye passes. Never waits for hand inference.
- **Camera analysis executor (single background thread):** Receives `ImageProxy` frames from CameraX, enforces the `ThermalGovernor` Hz budget, and submits frames asynchronously to `HandLandmarker.detectAsync`.
- **Coroutines `Dispatchers.IO`:** Direct LAN HTTP MJPEG stream reception and JSON input dispatch for `RemotePcClient`.
