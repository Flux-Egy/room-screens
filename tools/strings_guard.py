#!/usr/bin/env python3
"""
Negative-requirement string guard (R-35 to R-38, section 3.4 & 18.1).

Scans Android string resources and UI source strings for forbidden unverified claims:
  - R-35: claiming a third-party app/game runs inside this app ("runs minecraft",
          "plays windows games", "embedded app", etc.)
  - R-36: claiming hand tracking works in a VR headset/viewer without a recorded R-29 pass
  - R-37: hiding or omitting the "shared screen" framing for mirrored screens
  - R-38: claiming heat is solved without a recorded thermal log
  - Section 20 / 22: reference creator identity or iPhone support claim
"""

from __future__ import annotations

import argparse
import pathlib
import re
import sys

FORBIDDEN_PATTERNS = [
    (re.compile(r"\bruns\s+minecraft\b", re.IGNORECASE), "R-35: forbidden claim 'runs Minecraft'"),
    (re.compile(r"\bplays\s+windows\s+games\b", re.IGNORECASE), "R-35: forbidden claim 'plays Windows games'"),
    (re.compile(r"\bhand\s+(?:tracking|control)\s+works\s+in\s+(?:a\s+)?(?:headset|viewer)\b", re.IGNORECASE), "R-36: forbidden claim about hand control in viewer"),
    (re.compile(r"\bheat\s+(?:is\s+)?solved\b", re.IGNORECASE), "R-38: forbidden claim 'heat is solved'"),
    (re.compile(r"\bworks\s+on\s+iphone\b", re.IGNORECASE), "Section 3.4: forbidden iPhone availability claim"),
    (re.compile(r"\btested\s+on\s+poco\s+f7\b", re.IGNORECASE), "Section 2.4/2.5: phone model claimed tested without gate row"),
    (re.compile(r"\bdny-nx9\b", re.IGNORECASE), "Section 2.4: unverified reference device label in app UI"),
    (re.compile(r"noor\.rabieea", re.IGNORECASE), "Section 20/22: reference creator handle forbidden in app"),
    (re.compile(r"\btrue\s+stereo\s+passthrough\b", re.IGNORECASE), "Section 8.5: rear camera passthrough is monoscopic only"),
]

SCAN_GLOBS = [
    "**/src/main/res/**/strings*.xml",
    "**/src/main/kotlin/**/*.kt",
]


def scan_repo(repo_root: pathlib.Path) -> list[str]:
    violations: list[str] = []
    seen: set[pathlib.Path] = set()
    for pattern in SCAN_GLOBS:
        for path in sorted(repo_root.glob(pattern)):
            if path in seen or not path.is_file():
                continue
            seen.add(path)
            rel = path.relative_to(repo_root)
            text = path.read_text(encoding="utf-8", errors="replace")
            for line_no, line in enumerate(text.splitlines(), start=1):
                stripped = line.strip()
                # Skip comments that explain what NOT to claim
                if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("<!--"):
                    continue
                for regex, reason in FORBIDDEN_PATTERNS:
                    if regex.search(line):
                        violations.append(f"{rel}:{line_no}: {reason} -> {stripped}")
    return violations


def main() -> int:
    parser = argparse.ArgumentParser(description="Guard UI resources against forbidden unverified claims.")
    parser.add_argument("--root", default=".", help="Repository root directory")
    parser.add_argument("--output", help="Optional path to write report summary")
    args = parser.parse_args()

    repo_root = pathlib.Path(args.root).resolve()
    violations = scan_repo(repo_root)

    lines = [
        f"strings_guard: scanned {repo_root}",
        f"violations: {len(violations)}",
    ]
    lines.extend(violations)
    report = "\n".join(lines) + "\n"

    if args.output:
        out_path = pathlib.Path(args.output)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(report, encoding="utf-8")

    sys.stdout.write(report)
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
