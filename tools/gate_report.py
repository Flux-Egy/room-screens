#!/usr/bin/env python3
"""
Gate report generator and verifier (sections 13.2, 13.4, 18.3, 19.6).

Reads manual device measurement JSON files from evidence/results/*.json (if any)
and generates docs/GATES.md. Refuses to mark any gate PASSED unless all required
fields are present and the referenced evidence file exists on disk (and is not a
CI workflow link).
"""

from __future__ import annotations

import argparse
import json
import pathlib
import sys

GATES = [
    ("GT-1", "Hand pinch recognised with stereo on, phone in a named viewer"),
    ("GT-2", "Panel positional stability while walking (50 cm translation, <5 cm drift)"),
    ("GT-3", "15-minute thermal run: camera + hand tracking + 3 live panels, sampled every minute"),
    ("GT-4", "Controller mapping, each mapped button within 100 ms"),
    ("GT-5", "Dwell click fires within 100 ms of configured dwell and cancels on leave"),
    ("GT-6", "Typing on the on-screen keyboard with gaze or hand (10-char word, <=1 error)"),
    ("GT-7", "Web panel interactivity on a public page (load, scroll, follow link <=1 s)"),
    ("GT-8", "Mirror panel consent, non-dismissible shared-screen label, and stop behaviour"),
    ("GT-9", "Remote PC panel: first frame <=5 s from scan, pointer latency <=200 ms on LAN"),
    ("GT-10", "Roblox or CrazyGames playability inside a WebView, per title tested"),
    ("GT-11", "Zalith Launcher 2 launch-by-intent and mirror frame rate, per device"),
    ("GT-12", "Winlator launch-by-intent and mirror frame rate, per device"),
    ("GT-13", "Audio: environment ambience start/stop and ducking under panel audio"),
    ("GT-14", "Viewer readability: three testers read the same 12-word line at default distance"),
]


def load_measurements(results_dir: pathlib.Path, repo_root: pathlib.Path) -> dict[str, dict]:
    records: dict[str, dict] = {}
    if not results_dir.exists():
        return records
    for path in sorted(results_dir.glob("*.json")):
        data = json.loads(path.read_text(encoding="utf-8"))
        entries = data if isinstance(data, list) else [data]
        for entry in entries:
            gate_id = entry.get("gate_id", "").strip()
            if not gate_id:
                continue
            status = str(entry.get("status", "UNMEASURED")).upper()
            device = str(entry.get("device", "")).strip()
            evidence = str(entry.get("evidence_file", "")).strip()
            measured = str(entry.get("measured_value", "")).strip()
            procedure = str(entry.get("procedure", "")).strip()
            date = str(entry.get("date", "")).strip()

            if status == "PASS":
                if not device or not measured or not procedure or not date or not evidence:
                    raise ValueError(f"{path}: {gate_id} marked PASS without complete device/measurement/evidence fields.")
                if "github.com" in evidence and "/actions/" in evidence:
                    raise ValueError(f"{path}: {gate_id} cites a CI workflow URL as gate evidence (forbidden by section 19.6).")
                if not (repo_root / evidence).exists():
                    raise ValueError(f"{path}: {gate_id} evidence file does not exist: {evidence}")
            records[gate_id] = entry
    return records


def render_gates_markdown(records: dict[str, dict]) -> str:
    lines = [
        "# Real-Device Verification Gates",
        "",
        "Every gate below requires a real named device, a repeatable procedure, a measured value, and a saved evidence file (sections 13.2, 13.4, 19.6).",
        "An empty row is a **FAIL (unmeasured)**, not a pass. CI runs never fill gate rows.",
        "",
        "| Gate ID | Claim Under Test | Device (Model & Android) | Viewer | Procedure | Measured Value | Pass / Fail | Date | Evidence File |",
        "| --- | --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for gate_id, claim in GATES:
        rec = records.get(gate_id)
        if not rec:
            lines.append(f"| {gate_id} | {claim} | *(unmeasured)* | *(none)* | *(not yet run)* | *(unmeasured)* | **FAIL (unmeasured)** | *(n/a)* | *(none)* |")
        else:
            status = str(rec.get("status", "FAIL")).upper()
            lines.append(
                f"| {gate_id} | {claim} | {rec.get('device', '')} | {rec.get('viewer', 'none')} | "
                f"{rec.get('procedure', '')} | {rec.get('measured_value', '')} | **{status}** | "
                f"{rec.get('date', '')} | `{rec.get('evidence_file', '')}` |"
            )
    lines.append("")
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate and verify docs/GATES.md.")
    parser.add_argument("--root", type=pathlib.Path, default=pathlib.Path("."))
    parser.add_argument("--results-dir", type=pathlib.Path, default=pathlib.Path("evidence/results"))
    parser.add_argument("--output", type=pathlib.Path, default=pathlib.Path("docs/GATES.md"))
    parser.add_argument("--verify-against", type=pathlib.Path, help="Verify generated table matches this file")
    args = parser.parse_args()

    repo_root = args.root.resolve()
    records = load_measurements(repo_root / args.results_dir, repo_root)
    markdown = render_gates_markdown(records)

    out_path = args.output if args.output.is_absolute() else (repo_root / args.output)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(markdown, encoding="utf-8")

    if args.verify_against:
        ref = args.verify_against if args.verify_against.is_absolute() else (repo_root / args.verify_against)
        if not ref.exists() or ref.read_text(encoding="utf-8") != markdown:
            sys.stderr.write(f"gate_report: {ref} is out of sync with generated GATES.md\n")
            return 1
    sys.stdout.write(f"gate_report: wrote {out_path} ({len(records)} measured / {len(GATES)} total gates)\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
