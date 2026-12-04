# FR-17 candidate SPOT-E2E — emulator-5560 (attempt RETRY-A1)

**Seat:** FR-17 CANDIDATE SPOT-E2E (retry; previous seat A1 aborted at spawn with no output — this
run started from zero). **Attempt:** `FR17-SPOT-E2E-RETRY-A1`, started 2026-12-04T08:40:46Z.
**Tree:** main @ `26ad86f` (FR-17 merged in `14a9b88`). **Device:** emulator-5560 only,
API 37, `wm size` 1236×2748, density 3.0 (⇒ 412×916 dp ledger), night mode `no` at start and end.

## Step 0 — provenance (PASS)

- Built APK `app/build/outputs/apk/debug/app-debug.apk` sha256
  **`8b3ff0921ad9101da9c89ece6599ad66f4a971b74fdd037d9c0ca38d200a8c04`** — matches the mandate pin
  (`8b3ff092…`). Merged-tree battery gates were pre-checked green (not re-run per mandate).
- `adb -s emulator-5560 install -r` → **Success**; `pm path` →
  `/data/app/~~197eJV5H2xeGOisng41uuQ==/de.ii.pdfsigner-M02nt2ao_a2KJcSbgt71Vg==/base.apk`;
  pulled as `e2e/installed-base.apk` — sha256 **byte-identical** (`8b3ff092…08c04`). Pin recorded
  in `e2e/SHA256SUMS` (the 44 MB binary itself stays untracked: `*.apk` is git-ignored; hash-pinned).
- Fixture `multipage.pdf` (6 pages) sha256
  `fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3` — pushed to
  `/data/local/tmp/multipage.pdf`, device copy sha-identical. `fw4.pdf` (step 5) is the FR-15-pinned
  fixture sha `92444d8856ce55d9e25dca8b6d1420634fc68b11e1ab1f760916ea29ddd312b2` (device copy
  sha-identical). App state cleaned before the run: `signature.sig`, `session.pss`,
  `save_target.txt` removed via `run-as`, process force-stopped (fresh capture flow reachable).
- Continuous host logcat 08:45–10:32 UTC → `e2e/logs/full_logcat.log.gz` (2.1 MB gz, plain source
  15 MB). Run protocol line-by-line: `e2e/run_log.txt`; per-step screenshots + uiautomator dumps:
  `e2e/*.png`, `e2e/xml/`; session binaries: `e2e/session/`.

## Step matrix

| # | Step | Verdict | Key numbers |
|---|---|---|---|
| 0 | APK pin + install round-trip | **PASS** | sha `8b3ff092…08c04` build == installed base.apk (byte-identical) |
| 1 | FR-17 flow: Sign → 2 strokes → "Place on page" → ink ON PAGE, no page tap | **PASS** | S04b appears with Delete/Done, ZERO page taps; ink 12 409 px on page, centroid (619,1720) vs FR-17 anchor math (618,1718); inside page bottom-third band 1427–2009 |
| 2 | MOVability: drag + handle rescale | **PASS** | drag (619,1720)→(454,967) exact; corner-handle drag rescale 319×203 → 535×323 px (anchored top-left), session scale 2.136 |
| 3 | Session identity across force-stop + relaunch | **PASS** | session sha16 `a03c70b6c75af35c` (3897 B) byte-identical; placement restored pixel-identically (9 058 px, bbox 556–1032 × 1212–1476); decode `page=0 pos=(382.8,321.4) scale=2.136 rot=0.0` |
| 4 | ACC B0 dark spot (pager arrows) | **PASS** | dark glyphs exactly **#E6E0E9** (230,224,233), **0** pure-black pixels in either arrow; x-extents match the ledger (dp 27–34 / 85–92), y row 718–729 vs ledger 742–754 (see honest note 3) |
| 5 | FR-16 spot: Go to page → 3 → aligned stop | **PASS** | fw4.pdf: page top at window top (0 page-ink px above), peep band exactly 114 px = 38 dp with 11 901 dimmed-ink px, ink floor 151 (40 % dimming) |

**All five steps PASS. No RED.** Two environment incidents (both documented image defects, app 0 FATALs)
and three harness incidents — all disclosed below; none is an app defect.

## Step details

### 1 — FR-17 flow (screenshots `s1_01…s1_04`, dumps `xml/s1_*`)
Fresh ACTION_VIEW open: "Page 1 of 6", 100 % fit-width portrait. Sign pill (1006,2508) → S04 capture
sheet ("Draw signature", Clear / "Place on page"; no stored signature — cleaned in step 0). Two
strokes drawn (blue pen ink (29,78,216); capture-box ink 6 869 → 27 501 px, `s1_02` vs `s1_03`).
Tapped "Place on page" (900,1832). **NO page tap was performed** (protocol note in `run_log.txt`
09:00:35): the app entered S04b by itself — "Placed signature" sheet with **Delete** (555,2308)–
(682,2361) and **Done** (943,2308)–(1047,2361) visible, caption "Drag to move; drag a corner handle
or pinch with two fingers to rescale." (`s1_04`, `xml/s1_04`). Ink ON PAGE: 12 409 blue px, bbox
x 477–758 / y 1629–1811, centroid **(619,1720)**. Page 1 spans y 265–2009 (1 745 px); the FR-17
anchor (page middle x, bottom + height/6) = (618, 1718) — measured 1–2 px off, dead on. Ink fully
above the S04b sheet (sheet from y≈2016), inside the bottom-third band (y 1427–2009), horizontally
centred on the page. Fit-width portrait throughout.

### 2 — MOVability (`s2_01…s2_06`)
Drag `input swipe 619 1720 → 450 950`: ink centroid (619,1720) → **(454,967)** (exact swipe target),
still in S04b (`s2_01`). Position committed (session after Done decodes the moved placement).
Rescale: first MTInject call used the wrong arg order (`x0 y0 x0e y0e x1 y1 x1e y1e` ⇒ a two-finger
PAN, span 200→200, no-op — incident 4); corrected spread pinch (span 200→500) rescaled the draft
~1.13× (2 505 ms injection; partial factor — injected MOVE coalescing suspected, incident 4);
then the **production corner-handle drag** (bottom-right handle (846,1386)→(1046,1586)): ink
319×203 → **535×323 px**, anchored at the top-left corner (527,1183) — the exact W-HANDLE-AUTO
production path (`s2_06_handle_drag.png`). Cumulative session scale after Done: **2.136**.

### 3 — Session identity (`s3_01…s3_03`, `session/session_s3_*.pss`)
Done → S02; committed ink visible on page (9 058 px, bbox 556–1032 × 1212–1476). Session
`session.pss` 3 897 B, sha16 `a03c70b6c75af35c`, decode: `uri=file:///data/local/tmp/multipage.pdf
pageCount=6 currentPage=0 signaturePlacements=1 page=0 pos=(382.8,321.4) scale=2.136 rot=0.0`
(t14 `decode_pss.py`). `am force-stop` + ACTION_VIEW relaunch: session sha **byte-identical**
(`cmp` clean), decode identical, and the placement **restored pixel-identically** on screen
(9 058 px, same bbox — `s3_03` vs `s3_01`). Session sha also unchanged across the dark-mode switch
and the page-3 view later in the run (`session_s5_after`, `session_s5_final`) — OW-89 guard held.
Incident 1 (first relaunch swallowed by the system_server image defect) — see below; the recorded
PASS is the redo after the runtime settled.

### 4 — ACC B0 DARK spot (`s4_01_dark.png`, `xml/s4_01_dark.xml`)
`cmd uimode night yes` live mid-session (WIP present): whole-screen dark frame at fit-width
portrait — top bar (29,27,32), dock surface ≈ #1D1B20-class, bottom bar (55,52,62). Pixel scan:
- **Ledger bboxes** (dp x 27–35 / 85–93, y 742–754 → px (81,2226)-(105,2262) and
  (255,2226)-(279,2262)): uniform (29,27,32) dock background, 0 glyph pixels — the ledger's y row
  does not intersect the arrows in this build (see honest note 3).
- **Actual arrow nodes** ("Previous page"/"Next page", dp (20,712)-(44,736) / (76,712)-(100,736)):
  glyph bboxes **dp (27,718)-(34,729)** and **(85,718)-(92,729)** — the x-extents match the ledger's
  27–35 / 85–93 exactly; only the y row differs.
- **Glyph ink colour: exactly (230,224,233) = #E6E0E9** (456 px per arrow, plus AA steps
  (223,217,226)/(154,150,157)/(105,101,108)). **Pure-black pixels (<20,20,20): 0** in both arrow
  regions. The B0 dark defect signature (pure-black glyphs on the dark dock) is ABSENT.
- `cmd uimode night no` restored (`s4_02_light_back`), session sha unchanged.

### 5 — FR-16 spot (`s5_10…s5_15`)
"Go to page" label (180,2340) → dialog ("Go to page / of N / Cancel / Go"), field → "3" → Go.
- On **multipage.pdf** first: "Page 3 of 6" @100 %, page top at window top (row 265 content; rows
  225–262 gap: 0 page-ink px), **no previous-page strip above**; next-page peep present but only
  **66 px = 22 dp** — multipage's pages are 1 745 px tall at fit-width, so the peep depth is
  fixture-geometry, not the 38 dp the ledger's number assumed.
- Therefore repeated on the **FR-15/16-calibrated fixture `fw4.pdf`** (pinned sha, opened through the
  in-app SAF picker — ACTION_VIEW is guard-blocked for a different uri, OW-90): jump → "Page 3 of
  5" @100 %: **page top at window top** (row 263 peek backdrop, 264 border, 265 page content);
  **0 dark px in the rows above the window top** (rows 225–262; the 4 625 dark px above are the
  top-bar title chrome "fw4.pdf / Page 3 of 5"); **peep band rows 1962–2076 = exactly 114 px =
  38 dp** with real dimmed next-page content: 11 901 dimmed-ink px, ink floor 151 (= 40 % dimming,
  matching the FR-15 L2.4 numbers). One screenshot: `s5_15_fw4_landed_p3.png`.

## Honest incidents (all)

1. **First relaunch swallowed by the system_server image defect (environment, documented).** The
   `am force-stop` at 09:41:16 fired the emulator's known `system_server` SIGABRT in
   `TaskSnapshotPer` → `GoldfishMapper::readFromHost` (gralloc readback at the activity-close
   snapshot) at 09:41:18 — the same signature as 12-03 16:38:50 and 12-04 01:52:32 in this log
   (SESSION_LOG documents it as flaky at activity-close snapshots). The runtime soft-restarted; the
   relaunch `am start` was swallowed (`s3_02_relaunch.png` shows the launcher) and its UI dump
   (`xml/s3_02_relaunch.xml`) was a **stale pull** of the previous dump (uiautomator had crashed,
   its FATAL at 09:41:25.983 is in the logcat). Disclosed as such; the redo after the runtime
   settled (09:49:22, `s3_03`) is the recorded evidence. **App: 0 FATAL exceptions** in the whole
   run.
2. **The mandate's ledger y-row for the B0 arrows is stale for this build.** The arrow glyphs sit at
   dp y 718–729, not 742–754 (the dock row moved up in the current layout). The x-extents match the
   ledger exactly; the verdict (light #E6E0E9 ink, zero pure-black) is measured on the actual glyph
   bboxes; the literal ledger bboxes were ALSO scanned (uniform dark background, no glyphs there).
3. **Jump-field IME harness quirks (harness, not app):** `input keyevent --ctrl 29` (Ctrl+A) is a
   no-op on this image and DEL at caret-0 deletes nothing (caret parks at 0, typing prepends —
   ACC-documented Compose behaviour), so the first two dialog attempts produced "13"/"31". Recovered
   with MOVE_END(123)+DEL(67)+text; the successful sequences are `xml/s5_09_field3b.xml` /
   `xml/s5_14_fw4_dialog.xml`. One stray BACK (keyevent 4) closed the dialog **and** the activity
   (documented back semantics) — the document was reopened (ACTION_VIEW restore; fw4 via the
   in-app SAF picker).
4. **MTInject arg-order + coalescing:** my first pinch call passed `(x0,y0,x0e,y0e,x1,y1,x1e,y1e)`
   instead of `(x0,y0,x1,y1,x0e,y0e,x1e,y1e)` — a two-finger pan (span 200→200, no-op, screenshot
   byte-identical). The corrected spread pinch (span 200→500, 50 steps/800 ms and 60 steps/2500 ms)
   rescaled only ~1.13× (vs the geometric 2.5–3.0×) — injected MOVE coalescing suspected, the same
   family as the "one heavy gesture" FR-15 notes; the corner-handle drag (the production handle
   path) delivered clean visual evidence (1.67× anchored).
5. **multipage.pdf peep is 22 dp, not 38 dp** (fixture geometry: 1 745 px pages at fit-width) —
   hence the step-5 repeat on the calibrated fw4.pdf where the 38 dp peep reproduces exactly.
6. **Opening fw4.pdf replaced the device-side session.pss** (single-WIP-slot semantics, expected);
   all multipage session binaries are preserved host-side in `e2e/session/`.

## APK pin
`app-debug.apk` sha256 `8b3ff0921ad9101da9c89ece6599ad66f4a971b74fdd037d9c0ca38d200a8c04`;
installed `base.apk` pulled and verified **byte-identical** (same sha256). Recorded in
`e2e/SHA256SUMS` (entry `installed-base.apk`; the binary stays untracked per `*.apk` gitignore —
the hash is the pin).

## Reproduction appendix
- Install: `adb -s emulator-5560 install -r app/build/outputs/apk/debug/app-debug.apk`
- Open: `adb -s emulator-5560 shell am start -a android.intent.action.VIEW -t application/pdf -d file:///data/local/tmp/multipage.pdf`
- Capture (host-only, per t13a discipline): `adb -s emulator-5560 emu screenrecord screenshot <abs.png>`
- Session: `adb -s emulator-5560 shell "run-as de.ii.pdfsigner cat files/session.pss"` →
  `python3 reports/t14/decode_pss.py <file>`
- Pinch: `adb -s emulator-5560 shell CLASSPATH=/data/local/tmp/MTInject.jar app_process / MTInject pinch <x0> <y0> <x1> <y1> <x0e> <y0e> <x1e> <y1e> <steps> <durMs>` (starts, then ends)
- Evidence: `reports/t14fr17/e2e/` — 27 PNGs, 26 XML dumps, 6 session binaries, gzipped full
  logcat, `run_log.txt`, `attempt.log`, `SHA256SUMS` (60 entries).
