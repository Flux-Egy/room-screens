#!/usr/bin/env python3
"""
CC0 360-degree environment asset & provenance guard for Room Screens.

Verifies:
  1. All 9 required virtual environment equirectangular panoramas exist under
     app/src/main/assets/environments/<scene_id>.jpg, are valid JPEGs, have
     equirectangular 2:1 geometry (>=1024x512), and stay within size budget.
  2. All 9 matching preview thumbnails exist under
     app/src/main/assets/environments/thumb_<scene_id>.jpg, are valid JPEGs,
     and stay within size budget.
  3. docs/ASSETS.md documents every scene and specifies CC0 1.0 licensing.
  4. Zero reference video files or reference creator artifacts exist in repo.
"""

from __future__ import annotations

import argparse
import pathlib
import struct
import sys

REQUIRED_SCENES = (
    "beach",
    "dark_cinema",
    "luxury_lounge",
    "starry_night",
    "lake",
    "night_forest_campfire",
    "desert",
    "snow",
    "day_forest",
)

MAX_PANORAMA_BYTES = 2_500_000
MAX_THUMB_BYTES = 250_000
MIN_PANORAMA_WIDTH = 1024
MIN_PANORAMA_HEIGHT = 512
MIN_THUMB_WIDTH = 160
MIN_THUMB_HEIGHT = 90

FORBIDDEN_VIDEO_SUFFIXES = {".mp4", ".mov", ".mkv", ".avi", ".webm"}
FORBIDDEN_NAME_TOKENS = ("noor.rabieea", "noor_rabieea", "tiktok", "reference_frame")
SKIP_DIRS = {".git", ".gradle", "build"}


def read_jpeg_dimensions(path: pathlib.Path) -> tuple[int, int] | None:
    """Parse JPEG SOF marker dimensions using Python stdlib only."""
    data = path.read_bytes()
    if len(data) < 4 or data[0:2] != b"\xFF\xD8":
        return None
    pos = 2
    n = len(data)
    while pos < n:
        if data[pos] != 0xFF:
            pos += 1
            continue
        while pos < n and data[pos] == 0xFF:
            pos += 1
        if pos >= n:
            break
        marker = data[pos]
        pos += 1
        if marker in (0xD8, 0xD9, 0x01) or (0xD0 <= marker <= 0xD7):
            continue
        if pos + 2 > n:
            break
        seg_len = struct.unpack(">H", data[pos : pos + 2])[0]
        if seg_len < 2 or pos + seg_len > n:
            break
        # SOF0..SOF3, SOF5..SOF7, SOF9..SOF11, SOF13..SOF15
        if marker in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
            if seg_len >= 7:
                height, width = struct.unpack(">HH", data[pos + 3 : pos + 7])
                return width, height
        pos += seg_len
    return None


def verify_assets(repo_root: pathlib.Path) -> tuple[list[str], list[str]]:
    summary_lines: list[str] = []
    errors: list[str] = []

    env_dir = repo_root / "app" / "src" / "main" / "assets" / "environments"
    assets_md_path = repo_root / "docs" / "ASSETS.md"
    assets_md = assets_md_path.read_text(encoding="utf-8", errors="replace") if assets_md_path.exists() else ""

    if not assets_md_path.exists():
        errors.append("docs/ASSETS.md is missing")
    elif "cc0" not in assets_md.lower():
        errors.append("docs/ASSETS.md does not document CC0 1.0 licensing")

    total_bytes = 0
    for scene_id in REQUIRED_SCENES:
        pano = env_dir / f"{scene_id}.jpg"
        thumb = env_dir / f"thumb_{scene_id}.jpg"

        pano_info = "MISSING"
        if not pano.is_file():
            errors.append(f"Missing panorama: {pano.relative_to(repo_root)}")
        else:
            size = pano.stat().st_size
            total_bytes += size
            dims = read_jpeg_dimensions(pano)
            if dims is None:
                errors.append(f"Invalid JPEG panorama: {pano.relative_to(repo_root)}")
            else:
                w, h = dims
                ratio = w / float(h) if h else 0.0
                pano_info = f"{w}x{h} ({size // 1024} KB)"
                if w < MIN_PANORAMA_WIDTH or h < MIN_PANORAMA_HEIGHT:
                    errors.append(f"Panorama too small ({w}x{h}): {pano.relative_to(repo_root)}")
                if not (1.8 <= ratio <= 2.2):
                    errors.append(f"Panorama not 2:1 equirectangular ({w}x{h}, ratio={ratio:.2f}): {pano.relative_to(repo_root)}")
                if size > MAX_PANORAMA_BYTES:
                    errors.append(f"Panorama exceeds {MAX_PANORAMA_BYTES} bytes ({size}): {pano.relative_to(repo_root)}")

        thumb_info = "MISSING"
        if not thumb.is_file():
            errors.append(f"Missing thumbnail: {thumb.relative_to(repo_root)}")
        else:
            size = thumb.stat().st_size
            total_bytes += size
            dims = read_jpeg_dimensions(thumb)
            if dims is None:
                errors.append(f"Invalid JPEG thumbnail: {thumb.relative_to(repo_root)}")
            else:
                w, h = dims
                thumb_info = f"{w}x{h} ({size // 1024} KB)"
                if w < MIN_THUMB_WIDTH or h < MIN_THUMB_HEIGHT:
                    errors.append(f"Thumbnail too small ({w}x{h}): {thumb.relative_to(repo_root)}")
                if size > MAX_THUMB_BYTES:
                    errors.append(f"Thumbnail exceeds {MAX_THUMB_BYTES} bytes ({size}): {thumb.relative_to(repo_root)}")

        if assets_md and (scene_id not in assets_md.lower() and scene_id.replace("_", " ") not in assets_md.lower()):
            errors.append(f"docs/ASSETS.md does not document scene '{scene_id}'")

        summary_lines.append(f"  - {scene_id}: pano={pano_info}, thumb={thumb_info}")

    # Check repo hygiene: no reference videos or creator artifacts
    for path in repo_root.rglob("*"):
        if any(part in SKIP_DIRS for part in path.parts):
            continue
        if not path.is_file():
            continue
        lower_name = path.name.lower()
        if path.suffix.lower() in FORBIDDEN_VIDEO_SUFFIXES:
            errors.append(f"Forbidden video file in repository: {path.relative_to(repo_root)}")
        for token in FORBIDDEN_NAME_TOKENS:
            if token in lower_name:
                errors.append(f"Forbidden reference filename token '{token}': {path.relative_to(repo_root)}")

    header = [
        f"assets_guard: checked {len(REQUIRED_SCENES)} CC0 360 environments (total={total_bytes / (1024 * 1024):.2f} MB)",
        f"errors: {len(errors)}",
    ]
    return header + summary_lines, errors


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify CC0 360 environment panoramas, thumbnails, and ASSETS.md provenance.")
    parser.add_argument("--root", default=".", help="Repository root directory")
    parser.add_argument("--output", help="Optional path to write report summary")
    args = parser.parse_args()

    repo_root = pathlib.Path(args.root).resolve()
    summary_lines, errors = verify_assets(repo_root)

    lines = list(summary_lines)
    if errors:
        lines.append("failures:")
        lines.extend(f"  * {e}" for e in errors)
    report = "\n".join(lines) + "\n"

    if args.output:
        out_path = pathlib.Path(args.output)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(report, encoding="utf-8")

    sys.stdout.write(report)
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
