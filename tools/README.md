# Room Screens Offline Tools & Harnesses

All harnesses below run locally and in GitHub Actions without a connected phone:

- `strings_guard.py`: Scans Android string resources and Kotlin UI code for forbidden unverified claims (R-35 to R-38, section 3.4). Fails non-zero on match.
- `emoji_guard.py`: Enforces zero emoji, pictograph, or unicode UI symbol glyphs across `app/src`, `render-gl/src`, and `content-web/src` (vector drawables, Canvas paths, and inline SVGs must be used instead).
- `assets_guard.py`: Verifies all 9 CC0 1.0 equirectangular 360° panoramas (`<id>.jpg`) and preview thumbnails (`thumb_<id>.jpg`) exist under `app/src/main/assets/environments/`, are valid JPEGs within resolution and size budgets, are documented with CC0 provenance in `docs/ASSETS.md`, and confirms zero reference videos or creator files exist in the repository.
- `frame_diff.py`: Verifies camera liveness over a 60-second recording with a maximum allowed frozen-frame gap of 200 ms (R-01, section 4.4). Supports `--video`, `--frames-json`, and `--self-test`.
- `pose_replay.py`: Replays recorded/synthesised rotation-vector sequences (`test-harness/src/main/resources/sequences/pose_dwell_synthesised.jsonl`) through the dwell & 0.3° jitter-guard logic (R-03, R-05 to R-07).
- `gesture_replay.py`: Replays synthesised 21-landmark sequences covering pinch-drag, corner resize, open-palm anti-flicker toggle, fingertip point dwell, and 60-second open-hand zero-false-pinch check (R-09 to R-15).
- `thermal_log.py`: Records or summarizes 60-second thermal, battery, frame-time p50/p95, hand inference, panel count, and memory CSV logs for `GT-3` (section 14.4). Includes `--self-test`.
- `gate_report.py`: Generates and verifies `docs/GATES.md` from `evidence/results/*.json`. Refuses to mark any gate `PASS` without device model, procedure, measured value, date, and an on-disk evidence file (never a CI URL).
- `pc-host/pc_host.py`: LAN PC screen-streaming companion (`شاشتك بالنظارة`) with `--self-test` loopback verification (R-30).
