# Device Verification Test Plan

Run these numbered procedures on a named physical Android device after installing the CI-built `app-debug.apk`. Save all small evidence files (<= 10 MB: logs, CSVs, screenshots, short clips) under `evidence/<YYYY-MM-DD>-<device>/`, add JSON records under `evidence/results/`, and regenerate `docs/GATES.md` via `python3 tools/gate_report.py`.

## Prerequisite
1. Install `app-debug.apk` from the latest green CI run on `main`.
2. Open **Capabilities** from the top bar, tap **Copy All**, and save the output as `evidence/<date>-<device>/capability.txt`. Record the exact `Build` commit SHA.

## Core & Gate Procedures

### 1. R-01 — Live Rear Camera Background (60 s)
1. Grant rear camera permission when prompted.
2. Select environment `غرفتك` (Your Room).
3. Start an on-device screen recording and pan/move objects across the room for at least 65 seconds.
4. Run `python3 tools/frame_diff.py --video <recording.mp4> --output evidence/<date>-<device>/r01_frame_diff.json`.
5. Pass criterion: `duration_s >= 60.0` and `max_frozen_gap_ms <= 200.0`.

### 2. R-02 & R-03 — Panel Compositing & Rotation Anchoring
1. Open 3 panels from the Launcher (e.g., YouTube, Browser, Gallery).
2. Read the `Panel Δyaw°` value in the bottom-right debug readout while facing the center panel.
3. Rotate the phone 90° right and return to the original direction 10 times.
4. Pass criterion: panel stays within 2° of its original world direction in 10 of 10 returns.

### 3. GT-2 (R-04) — Positional Anchoring While Walking
1. Check `ARCore (optional)` in **Capabilities**.
2. Walk 50 cm sideways 10 times; measure apparent panel drift.
3. If ARCore is unavailable, verify the **Recenter** button repositions panels cleanly and record GT-2 as `FAIL (rotation-only fallback)` with device evidence.

### 4. GT-5 (R-05, R-06, R-07) — Centre Cursor, Highlight & Dwell Click
1. Ensure hand tracking is OFF; verify the white centre cursor is centred over both bright and dark regions.
2. Aim at a panel target 20 times: confirm highlight appears within 200 ms, pie fill starts within 100 ms, and activation fires at 1200 ms ± 100 ms.
3. Aim at a target for 700 ms then look away 20 times: confirm dwell cancels with 0 activations.

### 5. R-09 to R-16 — Single-View Hand Gestures
1. Tap **Hands** -> enable rear-camera hand tracking (30–60 cm in room daylight).
2. Test 20 thumb-index pinches (target: >= 19/20) and 60 s of open-hand movement (target: 0 false pinches).
3. Pinch the bottom handle bar: verify pink tint within 100 ms and 30 cm drag follows within 5 cm, staying on release.
4. Pinch the bottom-right corner bracket and drag outward 20 cm: verify width grows >= 50%.
5. Show open palm: verify palm button appears within 300 ms, toggles Launcher once after 600 ms steady hold, and does NOT flicker when held still for 3 seconds.
6. Point index finger at a launcher icon: verify target opens within 1 s and neighbouring icons never open.
7. Disable hand tracking in **Hands** settings: confirm overlay disappears and CPU usage drops in `adb shell top`.

### 6. GT-1 & GT-14 (R-28a, R-28b, R-29) — Stereo Mode, Viewer Fit & Hands Inside Viewer
1. Tap **VR / Viewer** -> **Run 6-Step Viewer Setup Wizard**.
2. Complete Step 1 (mount & slot check), Step 2 (bright Camera Cover Check — verify whether camera lens is clear or blocked by viewer plastic/strap), Step 3 (hand reach), Step 4 (Cardboard QR or manual IPD), Step 5 (stereo alignment), Step 6 (save named profile).
3. Enable **VR MODE** (R-28a): confirm side-by-side rounded views render together within 1 s and the **Monoscopic passthrough** badge is visible.
4. **GT-14:** Have 3 testers read the 12-word line at default distance in the named viewer; record pass/fail.
5. **GT-1:** With stereo ON and phone inside the named open-front viewer, attempt 20 pinches; record honest measured recognition count (a fail with evidence is a valid outcome).

### 7. GT-3 (R-38) — 15-Minute Sustained Thermal Run
1. Open 3 live panels with camera passthrough + hand tracking active.
2. Run `python3 tools/thermal_log.py --adb-minutes 15 --output evidence/<date>-<device>/gt3_thermal.csv`.
3. Confirm thermal governor trace transitions honestly and stops hand tracking with a visible notice if `SEVERE` is reached.

### 8. GT-4 (R-08) — Bluetooth HID Gamepad
1. Pair a standard Bluetooth HID gamepad via Android settings.
2. Test A/X (confirm), B (back), left stick (pointer), right stick (scroll), L1/R1 (launcher page / Cubes rotate), triggers (resize), Start (launcher). Measure 20 presses each.

### 9. GT-6 (R-24) & R-25 — Arabic/English Keyboard & Voice Search
1. Open a web panel, tap `⌨`: confirm Arabic layout opens within 500 ms; toggle `EN` and back. Type a 10-character word 5 times with gaze/hand (<= 1 error).
2. Tap `🎤`: speak a 3-word query 10 times; if no speech recognizer is installed, confirm button is disabled with rationale.

### 10. GT-7 (R-21), R-22, R-23, GT-13 (R-26, R-27) — Web, Media, Gallery & Environments
1. Open a public web page, scroll, follow a link (10x); test Google sign-in redirects to Custom Tab; test DRM URL displays explanation.
2. Open Gallery -> **Choose Video** -> verify playback with audio, play/pause icon sync (R-18), red X close (R-19), and expand/restore toggle (R-22).
3. Switch across all 10 environments (R-26): confirm < 1 s load and zero 360° wrap seam. Enable ambient audio (GT-13): confirm start < 2 s, stop < 500 ms on switch, and ducking during video playback.

### 11. GT-8 (R-37), GT-9 (R-30), GT-10 (R-34), GT-11, GT-12 — Mirror, Remote PC, Games & External Launchers
1. **GT-8:** Open Mirror Screen -> accept consent -> confirm non-dismissible `SHARED SCREEN` badge, persistent notification Stop button, and clean close on consent denial or screen lock.
2. **GT-9:** Start `python3 tools/pc-host/pc_host.py` on a LAN PC -> pair via QR JSON or manual `host:port:token` -> measure first frame (< 5 s) and pointer latency (< 200 ms) 5 times.
3. **Own Games (R-31..R-33):** Play Backrooms (0 -> 3 lights -> exit open, 3 runs), Cubes (solve level 1 -> unlocks level 2, undo/redo, 5x), The Island (build by day, enemies at night, 3 cycles).
4. **GT-10:** Load Roblox & CrazyGames web panels (R-34 home load <= 3 s); record separate playability result per title.
5. **GT-11 / GT-12:** With user-installed Zalith Launcher 2 or Winlator, open **VR / Viewer -> External Launchers**, verify intent launch + `SHARED SCREEN` mirror frame rate.

### 12. Section 17 Fallback Matrix Checks
Verify each failure state produces a visible, plain-language fallback without crashing:
1. Camera permission denied & permanently denied -> gradient environment + App Settings button.
2. Hand model missing -> hand input disabled with reason, gaze intact.
3. Panel cap (6 panels) -> refusal dialog with "Close one panel" action.
4. Mirror consent declined -> panel closes cleanly with no retry loop.
5. Unreachable PC host IP -> status banner + retry / manual entry.
6. Stereo uncomfortable -> one-tap switch back to Flat Single-View Mode.
