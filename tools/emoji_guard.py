#!/usr/bin/env python3
"""
Automated emoji & unicode glyph guard for Room Screens UI and OpenGL modules.

Ensures zero emoji, pictographs, dingbats, or unicode symbol-glyph fallbacks
appear in app/src, render-gl/src, and content-web/src (vector drawables, Canvas
paths, and inline SVGs must be used instead).
"""

from __future__ import annotations

import argparse
import pathlib
import re
import sys
import unicodedata

DEFAULT_DIRS = ("app/src", "render-gl/src", "content-web/src")
SCAN_SUFFIXES = {".kt", ".java", ".xml", ".html", ".js", ".css"}

UNICODE_ESCAPE_RE = re.compile(r"\\u([0-9a-fA-F]{4})")
HTML_HEX_ENTITY_RE = re.compile(r"&#x([0-9a-fA-F]{4,6});", re.IGNORECASE)
HTML_DEC_ENTITY_RE = re.compile(r"&#([0-9]{4,7});")


def is_forbidden_codepoint(cp: int) -> bool:
    if 0x1F000 <= cp <= 0x1FAFF:
        return True
    if 0x2600 <= cp <= 0x27BF:
        return True
    if 0x2300 <= cp <= 0x23FF:
        return True
    if 0x25A0 <= cp <= 0x25FF:
        return True
    if cp in (0xFE0F, 0x200D, 0x20E3, 0x229E, 0x21BA, 0x21BB):
        return True
    return False


def is_forbidden_utf16_escape(unit: int) -> bool:
    # Lead surrogates for U+1F000..U+1FBFF emoji planes
    if unit in (0xD83C, 0xD83D, 0xD83E):
        return True
    return is_forbidden_codepoint(unit)


def scan_repo(repo_root: pathlib.Path, dirs: tuple[str, ...]) -> tuple[int, list[str]]:
    scanned_files = 0
    violations: list[str] = []

    for rel_dir in dirs:
        base = repo_root / rel_dir
        if not base.exists():
            continue
        for path in sorted(base.rglob("*")):
            if not path.is_file() or path.suffix.lower() not in SCAN_SUFFIXES:
                continue
            scanned_files += 1
            rel_path = path.relative_to(repo_root)
            text = path.read_text(encoding="utf-8", errors="replace")
            for line_no, line in enumerate(text.splitlines(), start=1):
                stripped = line.strip()
                if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("<!--"):
                    continue

                for ch in line:
                    cp = ord(ch)
                    if is_forbidden_codepoint(cp):
                        name = unicodedata.name(ch, "UNKNOWN")
                        violations.append(
                            f"{rel_path}:{line_no}: forbidden glyph U+{cp:04X} ({name}) -> {stripped[:100]}"
                        )
                        break

                for match in UNICODE_ESCAPE_RE.finditer(line):
                    unit = int(match.group(1), 16)
                    if is_forbidden_utf16_escape(unit):
                        violations.append(
                            f"{rel_path}:{line_no}: forbidden unicode escape \\u{match.group(1)} -> {stripped[:100]}"
                        )
                        break

                for match in HTML_HEX_ENTITY_RE.finditer(line):
                    cp = int(match.group(1), 16)
                    if is_forbidden_codepoint(cp):
                        violations.append(
                            f"{rel_path}:{line_no}: forbidden HTML entity &#x{match.group(1)}; -> {stripped[:100]}"
                        )
                        break

                for match in HTML_DEC_ENTITY_RE.finditer(line):
                    cp = int(match.group(1))
                    if is_forbidden_codepoint(cp):
                        violations.append(
                            f"{rel_path}:{line_no}: forbidden HTML entity &#{match.group(1)}; -> {stripped[:100]}"
                        )
                        break

    return scanned_files, violations


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify zero emoji/unicode UI glyphs in app and render-gl sources.")
    parser.add_argument("--root", default=".", help="Repository root directory")
    parser.add_argument("--dirs", nargs="+", default=list(DEFAULT_DIRS), help="Relative directories to scan")
    parser.add_argument("--output", help="Optional path to write report summary")
    args = parser.parse_args()

    repo_root = pathlib.Path(args.root).resolve()
    scanned_files, violations = scan_repo(repo_root, tuple(args.dirs))

    lines = [
        f"emoji_guard: scanned {scanned_files} files across {', '.join(args.dirs)}",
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
