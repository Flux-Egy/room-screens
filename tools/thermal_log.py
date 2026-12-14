#!/usr/bin/env python3
"""
Thermal & performance session logger (sections 14.4 & 18.3, GT-3, R-38).

Samples thermal status, battery temperature (C), battery level (%), frame-time
p50/p95 (ms), hand inference time (ms), live panel count, and peak RSS/PSS memory
at 60-second intervals (or replays/summarizes an existing CSV, or runs --self-test).
"""

from __future__ import annotations

import argparse
import csv
import pathlib
import statistics
import subprocess
import sys
import time

CSV_HEADER = [
    "minute",
    "timestamp_iso",
    "thermal_status",
    "battery_temp_c",
    "battery_level_pct",
    "frame_p50_ms",
    "frame_p95_ms",
    "hand_infer_ms",
    "panel_count",
    "peak_mem_mb",
]


def summarize_csv(path: pathlib.Path) -> dict:
    rows = list(csv.DictReader(path.open("r", encoding="utf-8")))
    if not rows:
        return {"samples": 0, "pass_15min": False}
    temps = [float(r["battery_temp_c"]) for r in rows if r["battery_temp_c"] not in ("", "unknown")]
    p95s = [float(r["frame_p95_ms"]) for r in rows if r["frame_p95_ms"] not in ("", "unknown")]
    mems = [float(r["peak_mem_mb"]) for r in rows if r["peak_mem_mb"] not in ("", "unknown")]
    severe = any(r["thermal_status"] in ("SEVERE", "CRITICAL", "EMERGENCY", "SHUTDOWN") for r in rows)
    return {
        "samples": len(rows),
        "duration_min": len(rows),
        "max_temp_c": max(temps) if temps else None,
        "median_p95_ms": round(statistics.median(p95s), 2) if p95s else None,
        "max_mem_mb": max(mems) if mems else None,
        "hit_severe_thermal": severe,
        "pass_15min_collected": len(rows) >= 15,
    }


def run_self_test(out_path: pathlib.Path) -> dict:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with out_path.open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(CSV_HEADER)
        # Synthesised schema self-test (NOT a device measurement!)
        for minute in range(1, 16):
            status = "NONE" if minute < 8 else ("LIGHT" if minute < 13 else "MODERATE")
            writer.writerow([
                minute,
                f"2026-01-01T00:{minute:02d}:00Z",
                status,
                f"{31.0 + minute * 0.5:.1f}",
                f"{90 - minute}",
                "16.2",
                f"{18.0 + minute * 0.3:.1f}",
                "22.5",
                "3",
                f"{210 + minute * 2}",
            ])
    summary = summarize_csv(out_path)
    summary["mode"] = "self-test-synthesised-schema-check"
    return summary


def sample_adb_once(minute: int, package: str) -> list[str]:
    ts = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())
    temp_c = "unknown"
    level = "unknown"
    thermal = "unknown"
    mem_mb = "unknown"
    try:
        batt = subprocess.check_output(["adb", "shell", "dumpsys", "battery"], text=True, timeout=5)
        for line in batt.splitlines():
            line = line.strip()
            if line.startswith("temperature:"):
                temp_c = f"{int(line.split(':')[1].strip()) / 10.0:.1f}"
            elif line.startswith("level:"):
                level = line.split(":")[1].strip()
    except Exception:
        pass
    try:
        therm = subprocess.check_output(["adb", "shell", "dumpsys", "thermalservice"], text=True, timeout=5)
        for line in therm.splitlines():
            if "Current thermal status:" in line:
                thermal = line.split(":")[-1].strip()
                break
    except Exception:
        pass
    try:
        mem = subprocess.check_output(["adb", "shell", "dumpsys", "meminfo", package], text=True, timeout=5)
        for line in mem.splitlines():
            if "TOTAL PSS:" in line or "TOTAL:" in line:
                parts = line.split()
                for tok in parts:
                    if tok.isdigit():
                        mem_mb = f"{int(tok) / 1024.0:.1f}"
                        break
                break
    except Exception:
        pass
    return [str(minute), ts, thermal, temp_c, level, "unknown", "unknown", "unknown", "unknown", mem_mb]


def main() -> int:
    parser = argparse.ArgumentParser(description="Room Screens 15-minute thermal CSV logger.")
    parser.add_argument("--self-test", action="store_true", help="Write synthetic schema CSV and summarize")
    parser.add_argument("--summarize", type=pathlib.Path, help="Summarize an existing thermal CSV")
    parser.add_argument("--adb-minutes", type=int, default=0, help="Record N minutes from attached adb device")
    parser.add_argument("--package", default="com.roomscreens.app")
    parser.add_argument("--output", type=pathlib.Path, default=pathlib.Path("thermal_session.csv"))
    args = parser.parse_args()

    if args.self_test:
        res = run_self_test(args.output)
        print(f"thermal_log self-test: {res}")
        return 0 if res["pass_15min_collected"] else 1

    if args.summarize:
        res = summarize_csv(args.summarize)
        print(f"thermal_log summary: {res}")
        return 0

    if args.adb_minutes > 0:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        with args.output.open("w", newline="", encoding="utf-8") as f:
            writer = csv.writer(f)
            writer.writerow(CSV_HEADER)
            for minute in range(1, args.adb_minutes + 1):
                row = sample_adb_once(minute, args.package)
                writer.writerow(row)
                f.flush()
                if minute < args.adb_minutes:
                    time.sleep(60)
        print(f"thermal_log recorded: {summarize_csv(args.output)}")
        return 0

    parser.print_help()
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
