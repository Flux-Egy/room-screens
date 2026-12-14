#!/usr/bin/env python3
"""
Camera liveness frame-diff checker (R-01, sections 4.4 & 18.3).

Checks that a 60-second moving-scene recording never exhibits a frozen frame gap
exceeding 200 ms. Supports:
  - --video <path>: decodes frames using ffmpeg (when installed) into raw grayscale buffers
  - --frames-json <path>: reads timestamped frame-hash / mean-diff records (JSONL)
  - --self-test: runs synthetic passing and failing sequences to verify detector logic
"""

from __future__ import annotations

import argparse
import json
import pathlib
import shutil
import subprocess
import sys
from typing import Iterable


def evaluate_frame_diffs(
    samples: Iterable[tuple[float, float]],
    max_allowed_gap_ms: float = 200.0,
    min_change_threshold: float = 0.5,
    min_duration_s: float = 60.0,
) -> dict:
    """
    samples: iterable of (timestamp_ms, mean_abs_diff_from_prev_frame).
    A frame is considered live when diff >= min_change_threshold.
    """
    ordered = sorted(samples, key=lambda item: item[0])
    if len(ordered) < 2:
        return {
            "pass": False,
            "reason": "fewer than 2 frames",
            "frame_count": len(ordered),
            "duration_s": 0.0,
            "max_frozen_gap_ms": None,
        }

    first_ts = ordered[0][0]
    last_ts = ordered[-1][0]
    duration_s = (last_ts - first_ts) / 1000.0

    last_live_ts = first_ts
    max_gap_ms = 0.0
    frozen_events = 0

    for ts_ms, diff in ordered[1:]:
        gap = ts_ms - last_live_ts
        if diff >= min_change_threshold:
            if gap > max_gap_ms:
                max_gap_ms = gap
            if gap > max_allowed_gap_ms:
                frozen_events += 1
            last_live_ts = ts_ms
        else:
            if gap > max_gap_ms:
                max_gap_ms = gap

    tail_gap = last_ts - last_live_ts
    if tail_gap > max_gap_ms:
        max_gap_ms = tail_gap
    if tail_gap > max_allowed_gap_ms:
        frozen_events += 1

    passed = duration_s >= min_duration_s and max_gap_ms <= max_allowed_gap_ms
    reason = "ok"
    if duration_s < min_duration_s:
        reason = f"duration {duration_s:.2f}s < required {min_duration_s:.1f}s"
    elif max_gap_ms > max_allowed_gap_ms:
        reason = f"max frozen gap {max_gap_ms:.1f}ms > allowed {max_allowed_gap_ms:.1f}ms"

    return {
        "pass": passed,
        "reason": reason,
        "frame_count": len(ordered),
        "duration_s": round(duration_s, 3),
        "max_frozen_gap_ms": round(max_gap_ms, 2),
        "max_allowed_gap_ms": max_allowed_gap_ms,
        "frozen_events": frozen_events,
    }


def analyze_video_with_ffmpeg(video_path: pathlib.Path, fps: float = 30.0) -> list[tuple[float, float]]:
    if not shutil.which("ffmpeg"):
        raise RuntimeError("ffmpeg is not installed; install ffmpeg or pass --frames-json.")
    width, height = 160, 90
    frame_size = width * height
    cmd = [
        "ffmpeg",
        "-v",
        "error",
        "-i",
        str(video_path),
        "-vf",
        f"fps={fps},scale={width}:{height},format=gray",
        "-f",
        "rawvideo",
        "-",
    ]
    proc = subprocess.Popen(cmd, stdout=subprocess.PIPE)
    assert proc.stdout is not None
    samples: list[tuple[float, float]] = []
    prev: bytes | None = None
    idx = 0
    try:
        while True:
            buf = proc.stdout.read(frame_size)
            if len(buf) < frame_size:
                break
            ts_ms = idx * (1000.0 / fps)
            if prev is None:
                diff = 10.0
            else:
                diff = sum(abs(a - b) for a, b in zip(buf, prev)) / frame_size
            samples.append((ts_ms, diff))
            prev = buf
            idx += 1
    finally:
        proc.stdout.close()
        proc.wait()
    return samples


def run_self_test() -> dict:
    # 60.5 s at 30 Hz with continuous motion (synthesised)
    live_samples = [(i * (1000.0 / 30.0), 4.2) for i in range(1816)]
    live_res = evaluate_frame_diffs(live_samples)

    # 60.5 s at 30 Hz with a 350 ms freeze injected at frame 500..510 (synthesised)
    frozen_samples = [
        (i * (1000.0 / 30.0), 0.0 if 500 <= i <= 510 else 4.2)
        for i in range(1816)
    ]
    frozen_res = evaluate_frame_diffs(frozen_samples)

    ok = live_res["pass"] is True and frozen_res["pass"] is False
    return {
        "mode": "self-test-synthesised",
        "pass": ok,
        "live_case": live_res,
        "frozen_case": frozen_res,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="R-01 camera passthrough liveness frame-diff checker.")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--video", type=pathlib.Path, help="Screen recording video file")
    group.add_argument("--frames-json", type=pathlib.Path, help="JSONL of {ts_ms, diff}")
    group.add_argument("--self-test", action="store_true", help="Run synthetic unit self-test")
    parser.add_argument("--max-gap-ms", type=float, default=200.0)
    parser.add_argument("--output", type=pathlib.Path, help="Optional JSON output path")
    args = parser.parse_args()

    if args.self_test:
        result = run_self_test()
    elif args.video:
        samples = analyze_video_with_ffmpeg(args.video)
        result = evaluate_frame_diffs(samples, max_allowed_gap_ms=args.max_gap_ms)
        result["source"] = str(args.video)
    else:
        samples = []
        for line in args.frames_json.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            row = json.loads(line)
            samples.append((float(row["ts_ms"]), float(row["diff"])))
        result = evaluate_frame_diffs(samples, max_allowed_gap_ms=args.max_gap_ms)
        result["source"] = str(args.frames_json)

    encoded = json.dumps(result, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(encoded, encoding="utf-8")
    sys.stdout.write(encoded)
    return 0 if result["pass"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
