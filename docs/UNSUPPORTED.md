# Unsupported & Platform-Limited Features

This document states clearly what Android does not permit a normal application to do, why, and what Room Screens implements instead (sections 0.5, 10, and 15.4).

## 1. Cross-App Window Embedding in a 3D Scene
- **Platform limit:** Android only allows an app to launch its own activities onto a private `VirtualDisplay`. Embedding another app's live window inside a 3D OpenGL scene requires platform signature permissions and target-app opt-in.
- **What Room Screens does instead:** Shows external apps strictly as a **Shared Screen** via per-session user-consented `MediaProjection` (`content-mirror`) or via LAN PC screen mirroring (`content-remote`). Every mirrored panel carries a permanent, non-dismissible `SHARED SCREEN` badge.

## 2. Keystroke, Drag, or Text Injection Into a Mirrored App
- **Platform limit:** Cross-app event injection requires `INJECT_EVENTS` (a platform signature permission unavailable to normal apps).
- **What Room Screens does instead:** Mirrored panels are watch-only by default. An optional, user-enabled Accessibility Service (`MirrorTapAccessibilityService`, OFF by default, `canRetrieveWindowContent="false"`) supports single-tap `dispatchGesture` only, with per-tap confirmation and an immediate off switch. Keystrokes, drags, text injection, and reading other apps' content are never attempted. For full interactive desktop control inside the spatial view, use the LAN Remote PC panel (`tools/pc-host`).

## 3. DRM-Protected Video Capture & WebView Playback
- **Platform limit:** Hardware-backed Widevine/PlayReady DRM prevents screen capture (`FLAG_SECURE`) and frequently blocks playback inside embedded WebViews, rendering black frames.
- **What Room Screens does instead:** Detects protected media requests (`RESOURCE_PROTECTED_MEDIA_ID`) and known DRM domains, displays a plain-language explanation instead of a silent black rectangle, and provides an **Open in phone browser** button. DRM is never circumvented.

## 4. Google & Provider OAuth Inside WebView
- **Platform limit:** Google blocks OAuth sign-in inside embedded WebViews (`403 disallowed_useragent`), and Room Screens refuses to spoof or falsify its User-Agent string.
- **What Room Screens does instead:** Intercepts OAuth URLs (`accounts.google.com`, etc.) and launches an Android Custom Tab so the user signs in honestly in their browser and returns to the app.

## 5. True Stereo Depth Passthrough From One Rear Camera
- **Platform limit:** A single rear camera lens provides one viewpoint and cannot measure binocular depth.
- **What Room Screens does instead:** Samples the single camera texture once per eye with a small horizontal shift, labels it **Monoscopic passthrough** in UI and documentation, and treats MediaPipe hand depth as approximate.

## 6. Third-Party Launchers & Emulators (Zalith Launcher 2, Winlator)
- **Boundary & license policy:** Zalith Launcher 2 (GPL-3.0 with Section 7 terms) and Winlator are completely separate apps that the user installs independently. Room Screens bundles zero GPL code, zero game assets, and zero login/license workarounds. It only launches them by Android intent and can show them in a `SHARED SCREEN` mirror panel. Playability and frame rates are **UNPROVEN** until measured per device in `docs/GATES.md` (`GT-11`, `GT-12`).
- **Focus limit:** When a mirrored game or emulator takes foreground focus to receive touch/controller input, Room Screens is backgrounded; when Room Screens takes focus, the game may pause. Mirroring a PC over LAN (`content-remote`) is the recommended interactive path.

## 7. Forbidden Techniques (Never Implemented — Section 15.4)
Room Screens intentionally omits and forbids:
- Requesting or attempting `INJECT_EVENTS` or any signature permission.
- Hidden, unlabelled, or notification-dismissal-surviving screen capture.
- Reading another app's data, screen content, or accessibility tree.
- Disabling, spoofing, or bypassing thermal throttling, SELinux, verified boot, or DRM.
- Root, system-app installation, or custom ROM requirements.
- Bundling, patching, or re-signing any third-party app.
- Spoofing browser User-Agent strings to bypass site policies.

## 8. Out-of-Scope Platforms & Features
- **iOS:** Out of scope (Android 8.0+ / API 26+ only).
- **Accounts, cloud sync, analytics, ads, backend, or public release:** Explicitly out of scope.
