# Evidence Ledger

This ledger records what was actually observed in the reference footage versus what was only captioned, claimed, inferred, or unknown. No feature tagged UNPROVEN may be described as working, verified, or supported until a recorded test on a named device passes in `docs/GATES.md`.

## 3.1 Proven by pixels (SHOWN)

| ID | Behaviour | Reference Evidence | Gate Status |
| --- | --- | --- | --- |
| F-01 | Panels drawn over a live room view. | E1 00:00-00:02, 00:22-00:41; E3 00:05-00:19; E6 00:00-00:07; E7 00:00-00:18 | Unmeasured on device |
| F-03 | Panel toolbar pill: rewind, play/pause, forward, volume, shrink, expand, red X. Play/pause icon changes with state. | E1 00:22-00:41 (icon 00:36 play, 00:38.75 pause) | Unmeasured on device |
| F-04 | Pinch the handle bar under a panel to move it; bar tints pink while held. | E7 00:03.75-00:05.00 | Unmeasured on device |
| F-05 | Pinch the corner bracket to resize. | E3 00:14-00:18; E6 00:02-00:04; E7 00:05.75-00:07.75 | Unmeasured on device |
| F-06 | Wide panels bend toward the viewer. | E3 00:01, 00:12-00:13; E6 00:14-00:22; E7 00:19-00:24 | Unmeasured on device |
| F-08 | Launcher grid of service and game icons, two pages, top pill, and two labelled buttons: رتّب قدامي ("arrange in front of me") and خروج ("exit"). | E3 00:05-00:10; E5 00:00-00:02, 00:42; E7 00:00-00:03 | Unmeasured on device |
| F-10 | Web pages rendered in panels. | E3 00:01-00:04, 00:12-00:18 | Unmeasured on device |
| F-11 | YouTube in a large panel with a media bar; a smaller and a wider feed state. | E6 00:00-00:05; E7 00:03.5-00:07.75 | Unmeasured on device |
| F-12 | Instagram and TikTok landing/login pages in panels. | E6 00:06-00:07 | Unmeasured on device |
| F-13 | A video from the phone plays in a panel with a media bar and can fill the view. | E3 00:20-00:26 | Unmeasured on device |
| F-15 | An Arabic on-screen keyboard with a number row, مسافة ("space"), an EN key and enter. | E3 00:28-00:29; E4 00:14-00:15 | Unmeasured on device (GT-6) |
| F-16 | Environment menu replacing the room; six labelled thumbnails: شاطئ (beach), سينما مظلمة (dark cinema), غرفتك (your room), صالة فخمة (luxury lounge), ليل النجوم (starry night), بحيرة (lake); plus four more shown later: night forest with campfire, desert, snow, day forest. | E3 00:32-00:45; E7 00:19-00:35 | Unmeasured on device |
| F-18 | A "VR MODE" that splits the whole view into two side-by-side rounded views. | E4 00:06-00:13 (inset only) | Unmeasured on device (GT-1, GT-14) |
| F-20 | A white circle cursor fixed at screen centre; items under it highlight. | E2 00:12-00:18, 00:26-00:29 | Unmeasured on device |
| F-21 | Dwell feedback: the cursor fills like a pie while held on a target (click result cut off). | E2 00:19-00:23.7 | Unmeasured on device (GT-5) |
| F-23 | Hand tracking with a joint skeleton overlay; a pinch on the handle bar. | E1 00:36-00:41 | Unmeasured on device |
| F-25 | Hand tracking without an overlay: open palm, fingertip point, pinch-drag move, corner resize. | E7 00:00-00:07.75 | Unmeasured on device |
| F-26 | An open palm shows a round button beside the palm that follows the hand; its icon alternates between a grid and an X. | E7 00:00.0-00:02.75 | Unmeasured on device |
| F-27 | Backrooms game: yellow lobby, instruction boards, blue start button on a pedestal, locker, sofa, lamp; HUD pills "روح للزر الأزرق", "اضغط X حتى تبدي", "الباب انفتح"; maze with "اجمع ثلاث أضواء، وبعدين دوّر على باب الخروج" and counter "الأضواء: 0 من 3". | E5 00:03-00:41 | Unmeasured on device |
| F-28 | Block puzzle over the room: level grid titled مكعبات ("cubes"), numbered levels with locked slots, floating 3D pieces, transparent grid box, white ghost preview, toolbar with grid, swap, hint, undo, redo, mirror, rotate, "المرحلة 1". | E5 00:42-00:59 | Unmeasured on device |
| F-29 | Castle defence on a floating voxel island over the desk, top HUD with "اليوم 1", build menu headed "شنو تبني هنا؟", night with glowing shapes. | E6 00:23-00:38 | Unmeasured on device |
| F-30 | Roblox and CrazyGames home pages in panels. | E7 00:08-00:35 | Unmeasured on device (GT-10) |
| F-31 | Laptop companion window titled "شاشتك بالنظارة" showing a QR code; dialog with "متصل", device entry, "وقف" button; laptop desktop in a wide curved panel with a moving pointer. | E6 00:08-00:22 | Unmeasured on device (GT-9) |
| F-32 | Several panels at once: three image panels, YouTube plus TikTok, and Roblox plus CrazyGames plus YouTube. | E1 00:00; E6 00:06-00:07; E7 00:08-00:35 | Unmeasured on device |
| F-33 | Panel control bars: bottom bar (down, up, phone, microphone, search, forward) with a white handle bar, and media bar (replay back, play, replay forward, x1, expand, volume). | E3 00:01-00:02, 00:22-00:23; E6 00:02 | Unmeasured on device |
| F-35 | Diagnostic overlays: joint skeleton, and a red thermometer graphic with a number beginning "89" cut off at the frame edge, unit unreadable. | E1 00:36-00:41, 00:32-00:33 | Unmeasured on device (GT-3) |
| F-37 | A stated heat problem (claim, not measurement). | E1 00:31-00:39; E2 00:03 | Unmeasured on device (GT-3) |

## 3.2 Captioned only, or claimed without proof

| ID | Behaviour | Tag | Notes |
| --- | --- | --- | --- |
| F-02 | Panels keep their place in the room. | INFERRED | Turning shown; walking never shown. E2 00:07 says ARCore was removed. |
| F-07 | Adding and closing panels. | CLAIMED | "أضيف شاشات" E1 00:25; red X visible E1 00:32; closing never shown. |
| F-09 | What "arrange in front of me" and "exit" do. | UNKNOWN | Neither is pressed. |
| F-14 | Voice search. | CLAIMED | Microphone icon only, E3 00:27. |
| F-17 | Per-environment ambient sound (rain, fire). | CLAIMED | E7 00:23-00:24; audio track never analysed. Not verified against reference. |
| F-19 | Viewer prices, lens numbers, open-front version. | CAPTIONED | "3 thousand" vs "40 thousand" (no currency); lenses "31" and "42" (no unit). |
| F-22 | Controller input, and mouse/keyboard. | CLAIMED | E2 00:24-00:29; HUD strings X, L1, R1 E5; PS/Xbox/mouse/keyboard E7. No controller in frame. |
| F-24 | ARCore and hand tracking removed for heat and device coverage. | CAPTIONED | E2 00:03-00:11. |
| F-34 | Settings screens. | UNKNOWN | Never opened. |
| F-36 | Permission dialogs. | UNKNOWN | None appear. |
| F-38 | Android and iPhone availability. | CLAIMED | E2 00:10-00:11. Out of scope (Android only). |

## 3.3 The three unproven headline claims

- **GT-1**: Hand control while the phone is in a worn viewer with stereo mode on. Never shown. Every hand demo is single-view, one hand.
- **GT-2**: Panels staying put in the room when the user walks, not just turns. Never shown; ARCore was removed in E2.
- **GT-3**: Sustained heat with camera passthrough plus hand tracking plus three live panels for 15 minutes. Hand tracking was removed for heat in E2 and came back in E7 with no heat measurement.
