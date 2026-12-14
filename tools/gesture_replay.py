#!/usr/bin/env python3
"""
Gesture replay harness CLI (sections 18.3, R-09 to R-15).

Replays the synthesised 21-landmark JSONL sequences under
test-harness/src/main/resources/sequences/ and reports hits, misses,
and false positives.
"""

from __future__ import annotations

import argparse
import json
import math
import pathlib
import sys


def dist2d(a: list[float], b: list[float]) -> float:
    return math.hypot(a[0] - b[0], a[1] - b[1])


def is_extended(lm: list[list[float]], tip: int, pip: int, mcp: int) -> bool:
    w = lm[0]
    return dist2d(w, lm[tip]) > dist2d(w, lm[pip]) * 1.06 and dist2d(w, lm[pip]) > dist2d(w, lm[mcp]) * 1.02


def replay_file(path: pathlib.Path) -> dict:
    pinching = False
    pinch_frames = 0
    open_palm_since = None
    palm_activated = False
    last_palm_toggle = None
    palm_toggles = 0
    pointed_icon = None
    point_enter = None
    point_fired = False
    opened_icons: list[str] = []
    frames = 0
    synthesised = False

    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line:
            continue
        row = json.loads(line)
        frames += 1
        if row.get("synthesised", False):
            synthesised = True
        ts = float(row["ts_ms"])
        lm = row["landmarks"]
        target = row.get("target", {})

        scale = max(dist2d(lm[0], lm[12]), 0.05)
        ratio = dist2d(lm[4], lm[8]) / scale
        pinching = (ratio <= 0.44) if pinching else (ratio <= 0.35)
        if pinching:
            pinch_frames += 1

        idx_e = is_extended(lm, 8, 6, 5)
        mid_e = is_extended(lm, 12, 10, 9)
        rng_e = is_extended(lm, 16, 14, 13)
        pnk_e = is_extended(lm, 20, 18, 17)
        thb_e = dist2d(lm[4], lm[5]) > scale * 0.28
        spread = dist2d(lm[8], lm[12]) > scale * 0.12 and dist2d(lm[12], lm[16]) > scale * 0.10

        is_palm = (not pinching) and thb_e and idx_e and mid_e and rng_e and pnk_e and spread
        is_point = (not pinching) and idx_e and (not mid_e) and (not rng_e) and (not pnk_e)

        if is_palm:
            if open_palm_since is None:
                open_palm_since = ts
                palm_activated = False
            cooldown_ok = last_palm_toggle is None or (ts - last_palm_toggle) >= 500.0
            if (not palm_activated) and cooldown_ok and (ts - open_palm_since) >= 600.0:
                palm_activated = True
                last_palm_toggle = ts
                palm_toggles += 1
        else:
            open_palm_since = None
            palm_activated = False

        icon = target.get("launcher_icon_id")
        if is_point and icon:
            if pointed_icon != icon:
                pointed_icon = icon
                point_enter = ts
                point_fired = False
            elif (not point_fired) and point_enter is not None and (ts - point_enter) >= 250.0:
                point_fired = True
                opened_icons.append(icon)
        else:
            pointed_icon = None
            point_enter = None
            point_fired = False

    return {
        "file": path.name,
        "synthesised": synthesised,
        "frames": frames,
        "pinch_frames": pinch_frames,
        "palm_toggles": palm_toggles,
        "opened_icons": opened_icons,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Replay synthesised 21-landmark gesture sequences.")
    parser.add_argument(
        "--dir",
        type=pathlib.Path,
        default=pathlib.Path("test-harness/src/main/resources/sequences"),
    )
    parser.add_argument("--output", type=pathlib.Path)
    args = parser.parse_args()

    results = {}
    for path in sorted(args.dir.glob("gesture_*_synthesised.jsonl")):
        results[path.name] = replay_file(path)

    checks = {
        "pinch_drag_hit": results["gesture_pinch_drag_synthesised.jsonl"]["pinch_frames"] >= 9,
        "corner_resize_hit": results["gesture_corner_resize_synthesised.jsonl"]["pinch_frames"] >= 10,
        "open_palm_single_toggle_no_flicker": results["gesture_open_palm_synthesised.jsonl"]["palm_toggles"] == 1,
        "point_target_only": results["gesture_point_launcher_synthesised.jsonl"]["opened_icons"] == ["youtube"],
        "open_hand_60s_zero_false_pinch": results["gesture_open_hand_60s_false_pinch_synthesised.jsonl"]["pinch_frames"] == 0,
    }
    summary = {
        "synthesised_only": True,
        "pass": all(checks.values()),
        "checks": checks,
        "sequences": results,
    }
    encoded = json.dumps(summary, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(encoded, encoding="utf-8")
    sys.stdout.write(encoded)
    return 0 if summary["pass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
