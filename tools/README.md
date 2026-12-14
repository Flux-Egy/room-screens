# Room Screens Offline Tools & Harnesses

This directory contains offline verification scripts that run locally and in GitHub Actions without a connected phone:

- `strings_guard.py`: Scans Android string resources and Kotlin UI code for forbidden unverified claims (R-35 to R-38, section 3.4). Fails with exit code 1 on any match.
- `frame_diff.py`: Verifies camera liveness over a 60-second recording with a maximum allowed frozen-frame gap of 200 ms (R-01, section 4.4). Supports `--video`, `--frames-json`, and `--self-test`.
- `gate_report.py`: Generates and verifies `docs/GATES.md` from `evidence/results/*.json`. Refuses to mark any gate `PASS` without device model, procedure, measured value, date, and an on-disk evidence file (never a CI URL).

Additional harnesses added in subsequent phases:
- `pose_replay.py` (Phase 2)
- `thermal_log.py` (Phase 3)
- `gesture_replay.py` (Phase 4)
- `pc-host/` (Phase 6)
