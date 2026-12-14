# Bundled Assets, Provenance & Licenses

Zero frames, audio clips, captions, or branding from the reference videos are included in this repository.

| Asset Path | Description | Provenance / Source | Size / SHA-256 | License |
| --- | --- | --- | --- | --- |
| `app/src/main/assets/hand_landmarker.task` | MediaPipe Hand Landmarker float16 model bundle | Official Google MediaPipe model release: `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task` | 7,819,105 bytes; SHA-256 `fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1` | Apache-2.0 |
| `environments/.../ProceduralPanoramaGenerator.kt` | 9 seamless procedural equirectangular environments (`BEACH`, `DARK_CINEMA`, `LUXURY_LOUNGE`, `STARRY_NIGHT`, `LAKE`, `NIGHT_FOREST_CAMPFIRE`, `DESERT`, `SNOW`, `DAY_FOREST`) | Procedurally generated at runtime using periodic trigonometric functions | Generated in-memory (0 KB static binary) | Apache-2.0 (original code) |
| `environments/.../AmbientAudioController.kt` | Procedural per-environment ambient PCM loops | Procedurally synthesized at runtime via filtered noise & sine envelopes | Generated in-memory (0 KB static binary) | Apache-2.0 (original code) |
| UI Typography | English and Arabic RTL text rendering | Android system default fonts (Noto Sans / Noto Naskh Arabic provided by Android OS) | System-provided | Android Platform |
| `test-harness/.../sequences/*_synthesised.jsonl` | Synthesised pose and 21-landmark hand gesture replay sequences | Generated deterministically by project scripts and explicitly tagged `"synthesised": true` | ~42 KB total | Apache-2.0 (original data) |
