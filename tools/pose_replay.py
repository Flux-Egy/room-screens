#!/usr/bin/env python3
"""
Pose replay harness CLI (sections 18.3, R-03, R-05 to R-07).

Replays a JSONL sequence of rotation-vector poses (synthesised or recorded)
through a 40-degree forward target and dwell state machine with 0.3 deg jitter guard.
"""

from __future__ import annotations

import argparse
import json
import math
import pathlib
import sys


def replay_pose_sequence(
    path: pathlib.Path,
    dwell_ms: float = 1200.0,
    jitter_guard_deg: float = 0.3,
    panel_half_width_deg: float = 20.0,
    panel_half_height_deg: float = 11.25,
) -> dict:
    frames = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        frames.append(json.loads(line))

    current_target = None
    enter_ts = 0.0
    anchor = None
    fired = False
    activations = []
    cancellations = []
    synthesised = False

    for f in frames:
        ts = float(f["ts_ms"])
        yaw = float(f["yaw_deg"])
        pitch = float(f["pitch_deg"])
        if f.get("synthesised", False):
            synthesised = True

        on_target = abs(yaw) <= panel_half_width_deg and abs(pitch) <= panel_half_height_deg
        target = "center-panel" if on_target else None

        if target is None and current_target is not None and anchor is not None:
            drift = math.hypot(yaw - anchor[0], pitch - anchor[1])
            if drift <= jitter_guard_deg:
                target = current_target

        if target is None:
            if current_target is not None and not fired:
                cancellations.append({"ts_ms": ts, "target": current_target})
            current_target = None
            anchor = None
            fired = False
        elif target != current_target:
            if current_target is not None and not fired:
                cancellations.append({"ts_ms": ts, "target": current_target})
            current_target = target
            enter_ts = ts
            anchor = (yaw, pitch)
            fired = False
        else:
            if on_target:
                anchor = (yaw, pitch)
            if not fired and (ts - enter_ts) >= dwell_ms:
                fired = True
                activations.append({"ts_ms": ts, "target": current_target})

    passed = len(activations) == 1 and len(cancellations) == 1
    return {
        "source": str(path),
        "synthesised": synthesised,
        "frames": len(frames),
        "activations": activations,
        "cancellations": cancellations,
        "pass": passed,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Replay recorded/synthesised head-pose sequence.")
    parser.add_argument(
        "--input",
        type=pathlib.Path,
        default=pathlib.Path("test-harness/src/main/resources/sequences/pose_dwell_synthesised.jsonl"),
    )
    parser.add_argument("--dwell-ms", type=float, default=1200.0)
    parser.add_argument("--output", type=pathlib.Path)
    args = parser.parse_args()

    result = replay_pose_sequence(args.input, dwell_ms=args.dwell_ms)
    text = json.dumps(result, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(text, encoding="utf-8")
    sys.stdout.write(text)
    return 0 if result["pass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
