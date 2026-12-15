# Bundled Assets, Provenance & Licenses

All bundled virtual 360-degree environments and ML models are sourced exclusively from verified open-license upstream releases. Zero third-party proprietary or social-media media files are included in this repository.

## 360-Degree Virtual Environments (`app/src/main/assets/environments/`)

All 9 virtual environment equirectangular panoramas (`<id>.jpg`, `2048x1024`) and eye-level 16:9 preview thumbnails (`thumb_<id>.jpg`, `320x180`) are derived from official Poly Haven tonemapped HDRI JPG releases (8192x4096 source), published under **CC0 1.0 Universal (Public Domain Dedication)**. Total bundled footprint: **3.31 MB** across 18 JPEG files.

| Scene (`EnvironmentScene`) | Asset Files | Poly Haven Slug | Author(s) | Direct Source URL | License | Resolution | File Size (Panorama / Thumb) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `BEACH` (`beach`) | `beach.jpg`, `thumb_beach.jpg` | `umhlanga_sunrise` | Greg Zaal | `https://polyhaven.com/a/umhlanga_sunrise` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/umhlanga_sunrise.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 282 KB (289,062 B) / 11 KB (12,057 B) |
| `DARK_CINEMA` (`dark_cinema`) | `dark_cinema.jpg`, `thumb_dark_cinema.jpg` | `cinema_hall` | Sergej Majboroda | `https://polyhaven.com/a/cinema_hall` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/cinema_hall.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 290 KB (297,461 B) / 12 KB (12,866 B) |
| `LUXURY_LOUNGE` (`luxury_lounge`) | `luxury_lounge.jpg`, `thumb_luxury_lounge.jpg` | `wooden_lounge` | Greg Zaal | `https://polyhaven.com/a/wooden_lounge` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/wooden_lounge.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 255 KB (261,320 B) / 14 KB (14,569 B) |
| `STARRY_NIGHT` (`starry_night`) | `starry_night.jpg`, `thumb_starry_night.jpg` | `rogland_clear_night` | Greg Zaal | `https://polyhaven.com/a/rogland_clear_night` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/rogland_clear_night.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 388 KB (397,376 B) / 12 KB (12,333 B) |
| `LAKE` (`lake`) | `lake.jpg`, `thumb_lake.jpg` | `bell_park_pier` | Greg Zaal | `https://polyhaven.com/a/bell_park_pier` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/bell_park_pier.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 237 KB (242,855 B) / 10 KB (11,232 B) |
| `NIGHT_FOREST_CAMPFIRE` (`night_forest_campfire`) | `night_forest_campfire.jpg`, `thumb_night_forest_campfire.jpg` | `satara_night` | Greg Zaal | `https://polyhaven.com/a/satara_night` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/satara_night.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 408 KB (418,382 B) / 14 KB (15,133 B) |
| `DESERT` (`desert`) | `desert.jpg`, `thumb_desert.jpg` | `goegap` | Greg Zaal | `https://polyhaven.com/a/goegap` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/goegap.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 294 KB (301,531 B) / 11 KB (11,713 B) |
| `SNOW` (`snow`) | `snow.jpg`, `thumb_snow.jpg` | `snowy_forest_path_01` | Oliksiy Yakovlyev | `https://polyhaven.com/a/snowy_forest_path_01` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/snowy_forest_path_01.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 438 KB (448,912 B) / 19 KB (19,962 B) |
| `DAY_FOREST` (`day_forest`) | `day_forest.jpg`, `thumb_day_forest.jpg` | `rainforest_trail` | Dimitrios Savva, Jarod Guest | `https://polyhaven.com/a/rainforest_trail` (`https://dl.polyhaven.org/file/ph-assets/HDRIs/extra/Tonemapped%20JPG/rainforest_trail.jpg`) | CC0 1.0 Universal | `2048x1024` / `320x180` | 654 KB (670,611 B) / 28 KB (29,256 B) |

> Processing notes: Each source 8192x4096 Poly Haven CC0 tonemapped JPG was verified against its upstream API MD5 checksum, resized with Lanczos resampling to 2048x1024 progressive JPEG for fast mobile GPU upload, and horizon-cropped to 320x180 (16:9) for crisp preview cards. `dark_cinema.jpg` applies a subtle cinema-dimming exposure grade to the CC0 `cinema_hall` source so floating 3D windows retain high contrast; `night_forest_campfire.jpg` applies a slight midtone lift to the CC0 `satara_night` source for mobile OLED legibility.

## Other Bundled & Generated Assets

| Asset Path | Description | Provenance / Source | Size / SHA-256 | License |
| --- | --- | --- | --- | --- |
| `app/src/main/assets/hand_landmarker.task` | MediaPipe Hand Landmarker float16 model bundle | Official Google MediaPipe model release: `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task` | 7,819,105 bytes; SHA-256 `fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1` | Apache-2.0 |
| `environments/.../EnvironmentCatalog.kt` (`ProceduralPanoramaGenerator`) | Procedural fallback equirectangular generator used for `YOUR_ROOM` or missing-asset recovery | Procedurally generated at runtime using periodic trigonometric functions | Generated in-memory (0 KB static binary) | Apache-2.0 (original code) |
| `environments/.../EnvironmentCatalog.kt` (`AmbientAudioController`) | Procedural per-environment ambient PCM loops | Procedurally synthesized at runtime via filtered noise & sine envelopes | Generated in-memory (0 KB static binary) | Apache-2.0 (original code) |
| UI Typography | English and Arabic RTL text rendering | Android system default fonts (Noto Sans / Noto Naskh Arabic provided by Android OS) | System-provided | Android Platform |
| `test-harness/.../sequences/*_synthesised.jsonl` | Synthesised pose and 21-landmark hand gesture replay sequences | Generated deterministically by project scripts and explicitly tagged `"synthesised": true` | ~42 KB total | Apache-2.0 (original data) |
