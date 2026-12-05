# C1 — OWED-DARK-PAGE implementation evidence

- Branch: `close-c1-impl`; base: `6a5b728a5e8f667bfe0db087cf6a7ef455d79a97`.
- Evidence-finalization attempt: `C1-EVIDENCE-FINALIZATION-20261205T211504Z` (started 2026-12-05T21:15:04Z).
- Device: `emulator-5560` only, AVD `acc3_a37`, 1236 x 2748 px at 480 dpi (412 x 916 dp, 3 px/dp), portrait, three-button navigation.
- Document/state for the numbered stills: `file:///data/local/tmp/multipage.pdf`, cold-start default **fit-width = 100%**, page 1 except the deliberately scrolled boundary capture `03`; no zoom gesture was used. The live-toggle pair keeps the same open document, page and zoom.
- Capture path: the emulator **console** command `adb -s emulator-5560 emu screenrecord screenshot /abs/path.png` (through `grab`/`shot`). Guest `screencap` was not used.
- The binding design target is `docs/design/DARK_PAGE_TREATMENT_2026-12-04.md` as amended by `reports/BOARD_C1_DARK_PAGE_VERDICT.md`. That verdict accepted the **design target**, not this implementation. **No implementation/board acceptance is claimed here.**

## Code summary

### Theme tokens and switches

`app/src/main/java/de/ii/pdfsigner/ui/document/SurfaceColors.kt` is the single paint table. It resolves, as one all-or-fallback table from the live `Context` resources:

| Token | Light | Night | Role |
|---|---:|---:|---|
| `document_surface_background` / `window` | `#FEF7FF` | `#141218` | Window, gutters, gap and peep blend base |
| `page_placeholder` | `#FFFFFF` | `#2B2930` | Whole page before its first tile / empty state |
| `page_paper` | `#FFFFFF` | `#FFFFFF` | Opaque paper under a started page |
| `page_tile_placeholder` | `#E8E8E8` | `#FFFFFF` | Pending tile inside a started page |
| `page_placeholder_tile` | `#E8E8E8` | `#00000000` | Pending tile before page start; transparent at night so bars remain visible |
| `page_outline` | `#CAC4D0` | `#49454F` | Page outline |
| `page_shadow` | `#2E000000` (18%) | `#73000000` (45%) | 2 dp page shadow |
| `page_skeleton_bar` | `#E8E8E8` | `#49454F` | Placeholder skeleton bars |
| `capture_surface_background` | `#FFFFFF` | `#2B2930` | S04 capture surface |

`res/values/bools.xml` and `res/values-night/bools.xml` add `page_outline_inset=false/true` and `page_placeholder_skeleton_bars=false/true`. Thus light keeps the centred hairline and bare placeholder, while night uses an inset ring and skeleton bars. Resource-less JVM tests use the matching `SurfaceColors.LIGHT` / `DARK` tables.

### Surface behaviour

`app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt` now:

- re-resolves every paint at construction, `onAttachedToWindow`, and `onConfigurationChanged`; re-attach is essential because the process-scoped surface can enter a recreated activity's window without a configuration diff;
- tracks `pageStarted` per page, reset on document attach/detach; the first delivered tile switches that page from the placeholder sheet to opaque white paper while remaining tiles stream;
- draws night placeholder skeleton bars (8 dp high, rx 4, 24 dp inset) and a 1 dp inset outline ring in view pixels; light retains the historical centred stroke;
- derives the peep blend from the resolved window paint, and retains true-white PDF bitmaps without tint, alpha, colour-filter, or inversion;
- emits debug-only fixed-code/colour-integer theme-resolution diagnostics through `AppLog`.

`app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt` installs `backgroundColourOverrideProvider` for the S04 capture surface, so that colour is also re-resolved rather than frozen in the process-scoped graph. The fixed `backgroundColourOverride` remains available to witnesses.

Witnesses: `app/src/test/java/de/ii/pdfsigner/ui/document/C1DarkPageWitnessTest.kt` (8 tests) and `SurfaceColorsTokenTableTest.kt` (5 tests), covering AC-1/2/3/4/5/6/7/8 paint logic, resource-table completeness and light/night token values.

## Gate results

Counts below were parsed from the test-result `TEST-*.xml` files (`tests`, `failures`, `errors`, `skipped`) after the logged tasks. All listed test tasks have zero failures/errors/skips. Logs are under `reports/close_c1/impl_gates/`.

| Gate / evidence | XML count | Result |
|---|---:|---|
| Focused C1 run 6, `focused_c1_tests_run6.log` | 13 = 8 paint + 5 token | `BUILD SUCCESSFUL`, `EXIT=0` |
| `:app:testDebugUnitTest` | 369 / 56 suites | `BUILD SUCCESSFUL`, `EXIT=0` |
| `:app:testReleaseUnitTest` | 369 / 56 suites | `BUILD SUCCESSFUL`, `EXIT=0` |
| `:app:frHarnessTest` | 10 / 3 suites | `BUILD SUCCESSFUL`, `EXIT=0` |
| `:app:frHarnessReleaseTest` | 10 / 3 suites | `BUILD SUCCESSFUL`, `EXIT=0` |
| `:font:test` | 65 / 6 suites | green in `modules_test.log` |
| `:freetext:test` | 36 / 4 suites | green in `modules_test.log` |
| `:forms:test` (debug + release) | 32 + 32 / 2 + 2 suites | green |
| `:export:test` (debug + release) | 11 + 11 / 2 + 2 suites | green |
| `:session:test` | 43 / 7 suites | green |
| `:pdfbox:testDebugUnitTest` | 51 / 7 suites | green |
| `:ui:testDebugUnitTest` + `:ui:testReleaseUnitTest` | 56 + 56 / 8 + 8 suites | green |
| standalone `ink:test` | 34 / 5 suites | corrected rerun `BUILD SUCCESSFUL`, `EXIT=0`, 21:20:22–21:21:06Z |
| `:core:test`, `:pdfbox-shims:test`, `:ui-preview:testDebugUnitTest` | `NO-SOURCE` | successful/no tests |
| `assembleDebug`, `assembleRelease` | no test XML | both `BUILD SUCCESSFUL`, `EXIT=0` |

`modules_test.log` is `EXIT=0`; `_done.txt` records `ALL GATES DONE 2026-12-05T20:51:52Z`. One bookkeeping correction: the original `ink` line in `run_gates.sh` tried `cd ink && ./gradlew`, but the wrapper is at the repository root. That runner error (`EXIT=127`, not a test failure) was corrected to `../gradlew`; the standalone ink gate was rerun successfully as shown above, and `run_gates.sh` now carries the correction.

## Capture commands and chronology (UTC)

All shell snippets start with `source reports/close_c1/impl/capture_lib.sh`, which fixes `S=emulator-5560`, `DOC=file:///data/local/tmp/multipage.pdf`, and the console-only `grab` implementation. `cold_doc` performs the expressly permitted disposable-session `am force-stop`, `pm clear`, launch, and stability wait. `night yes|no` calls `adb -s emulator-5560 shell cmd uimode night yes|no`.

| Evidence | Command / action | Timestamp(s) |
|---|---|---|
| `01_night_cold_loaded_p1.png` | `night yes`; `cold_doc`; `shot 01_night_cold_loaded_p1` | night 20:47:50; cold start 20:47:51; stable 20:47:56; shot 20:47:58 |
| `03_night_page_boundary_gap_peep.png` | Same night/document setup; vertical drag logged as `dy=800px`; `wait_stable 40`; `shot 03_night_page_boundary_gap_peep` | drag 20:48:36; stable 20:48:39; shot 20:48:42 |
| `rec_heavy.txt`, `02_night_placeholder.png` | `record_cold.sh /data/local/tmp/c1_heavy.pdf heavy`; console screenrecord at 60 fps, ffmpeg frame extraction; selected `frames/f0048.png` (t=0.783 s) | recording 20:54:27.571; launch returned 20:54:28.224 |
| `rec_slow1.txt`, `rec_slow1_placeholder_f0046.png` | `record_cold.sh /data/local/tmp/c1_slow.pdf slow1`; selected stable placeholder `frames/f0046.png` (t=0.750 s) | recording 21:00:08.639; launch returned 21:00:09.243 |
| `05_light_before_toggle_reference.png` | `night no`; `cold_doc`; `shot light_before_live_toggle` | cold light start 21:17:16; stable 21:17:20; shot 21:17:23 |
| `04_night_live_toggle.png` | With that document still open: **no force-stop/pm clear**; `night yes`; `sleep 2`; `wait_stable 40`; `sleep 1.5`; `shot 04_night_live_toggle` | toggle 21:17:23; stable 21:17:27; shot 21:17:29 |
| `05_light_regression.png` | With the same document still open: **no force-stop/pm clear**; `night no`; `sleep 2`; `wait_stable 40`; `sleep 1.5`; `shot 05_light_regression` | toggle 21:17:30; stable 21:17:34; shot 21:17:36 |

The retained `capture_log.txt` contains the shot hashes and state transitions. The raw swipe coordinate arguments for capture `03` were not persisted; only the logged vertical delta and the resulting settled frame are claimed.

## Pixel measurements

Measurements are direct Pillow RGB samples of the committed PNGs (origin at top-left). `01`, `03`, `04`, `05`, and the light reference are raw console stills. `02` and the auxiliary recording frames come from VP9 screenrecord, so their values include small codec drift; the actual values and nominal token are both reported rather than silently treating the video as raw pixels.

| Capture | Measurements |
|---|---|
| `01_night_cold_loaded_p1.png` | Window at x=618, y=2019–2044: `#141218`. Page top outline y=264–266, bottom y=2010–2012, left x=0–2 and right x=1233–1235: `#49454F`. Shadow y=2013–2017 at x=618: `#0B0A0D`. Paper at (618,300), (618,600), (618,1000), (100,1000): `#FFFFFF`. Peep at x=618, y=2048–2075: `#727174`. Page interior crop x=3–1232, y=267–2006: 2,100,417 `#FFFFFF` pixels and **0** `#2B2930` pixels. |
| `02_night_placeholder.png` (`rec_heavy/frames/f0048.png`) | Dominant page sample at (618,300), (618,600), (200,300), (1100,1600): actual `#29272F`, within 2/channel of placeholder `#2B2930`. Window: actual `#131217`, within 1 of `#141218`. Top/left outline: actual `#48444F`, within 1 of `#49454F`. Skeleton at x=400: y=351 `#49454E`, y=352–373 `#48444F`, y=374 `#48444D` (nominal bar `#49454F`). Placeholder peep at (618,2075): `#1B1A1F`, within 2/channel of `#1D1B21`. Timeline sample: `white=0`, `forbidden=0`. |
| `03_night_page_boundary_gap_peep.png` | Window strip at x=618, y=255–263: `#141218`. Page paper at (618,300), (618,600), (618,1000): `#FFFFFF`. Left/right page outlines x=0–2 / 1233–1235 at y=1000: `#49454F`. At x=618 the boundary/peep band y=1998–2075 is `#727174` (the later started page at 40%); its y=2076–2077 top outline is `#49454F`. |
| `04_night_live_toggle.png` | Same settled geometry and samples as `01`: window `#141218`; outline `#49454F`; paper `#FFFFFF`; shadow `#0B0A0D`; peep `#727174`. Below the 240 px status/chrome boundary, this live-toggle frame is **pixel-identical to cold-night `01`** (0 differing pixels). Across the whole frame only 1,572 pixels differ, all in y=18–54 (status glyphs/clock). |
| `05_light_regression.png` | Window `#FEF7FF`; paper `#FFFFFF`; light outline `#CAC4D0` with the historical centred-edge blend (`#E4E1E7` at (618,265), then white); peep `#FEFAFF`. Its SHA-256 is exactly the same as `05_light_before_toggle_reference.png`: the light -> night -> light round trip is byte-identical. |

## AC-1 … AC-8 evidence table

| AC | Evidence and measurements | Status supported by this package |
|---|---|---|
| **AC-1 window** | `01`/`04`: window and inter-page gap `#141218`; `03`: window strip `#141218`. Night resource token and `SurfaceColorsTokenTableTest` pin `#141218`; `#2B2930` is confined to page placeholders. | Evidenced for the captured full-width portrait states; no gutter/landscape still claimed. |
| **AC-2 placeholder** | `02`: page `#29272F` (VP9; nominal `#2B2930` ±2), outline/bars `#48444F` (nominal `#49454F` ±1), placeholder peep `#1B1A1F` (nominal `#1D1B21` ±2). Skeleton geometry is visible at x=400, y=351–374. Paint witness also checks page colour, bars, inset outline and transparent pending tiles. | Evidenced; codec caveat is explicit above. |
| **AC-3 no white flash** | `rec_heavy.txt`: placeholder f0046–f0063 all have `white=0`, `forbidden=0`; paper begins f0064. `rec_slow1.txt`: stable placeholder f0043–f0046 has `white=0`, `forbidden=0`; paper begins f0047. Chosen f0048/f0046 frames are preserved. | Cold-start ordering evidenced by frame timelines; no claim for unrecorded flows. |
| **AC-4 paper fidelity** | `01`, `03`, `04`: paper `#FFFFFF`; started-page interior has 0 `#2B2930` pixels in the sampled full-page crop. `pageStarted` switches the whole sheet, not individual patches. PDF bitmap draw path remains unmodified. | Evidenced for loaded/streaming states represented here; the AC's master-specific blue-ink coordinates are not claimed for this different fixture. |
| **AC-5 outline + shadow** | `01`/`04`: 3 px `#49454F` top/bottom/left/right outline and `#0B0A0D` shadow below; `02`: placeholder outline/bars; `03`: undimmed peep outline. Light `05`: historical centred `#CAC4D0` hairline. | Evidenced in portrait captures. |
| **AC-6 next-page peep** | `01`/`03`/`04`: `#727174` exactly at the measured peep samples (tolerance ±2 allowed). Placeholder peep in `02`: actual `#1B1A1F`, within ±2 of `#1D1B21`. | Evidenced. |
| **AC-7 light regression** | `05` retains `#FEF7FF` window, white paper, `#CAC4D0` outline and `#FEFAFF` peep. `05` is byte-identical to the pre-toggle light reference. Token tests pin every historical light literal. | Round-trip identity evidenced; historical equality is token/test-based, not a pre-C1 device-baseline comparison. |
| **AC-8 theme re-resolution** | Live light -> night toggle with the document open produced `04`; below y=240 it matches cold-night `01` exactly. Live night -> light produced `05`, byte-identical to the light reference. Unit witnesses cover configuration changes, re-attach without config dispatch, capture-surface provider, placeholder and per-page started state. | No stale-paint blocker observed in the requested loaded-document captures. |

## Environment history, limits, and honest gaps

- `docs/SESSION_LOG.md` records the 2026-12-05 **19:08:43Z kernel cgroup OOM kill**: a Python process invoked the OOM killer; QEMU victims included this lane's `emulator-5560` (about 20.3 GB anon RSS) and another lane's `emulator-5620` (about 9.0 GB). The C1 lane restarted `emulator-5560` at **19:29:38Z** with the recorded AVD/launch parameters. The captures above are from that restarted instance.
- Guest `screencap` aborts on this AVD (`Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma`, 72-byte output; `impl_gates/screencap_abort.txt`). All numbered C1 stills therefore use the working host-side **emulator console screenshot** path, as did the earlier R3 captures.
- The two recording timelines and selected recording frames are VP9-derived, not raw framebuffer PNGs; no colour correction was applied. Exact token conformance is additionally pinned by the XML resource tests and raw-still samples.
- This is emulator evidence only. No GrapheneOS/Pixel real-device run, landscape/gutter capture, rotation, document-switch recording, S04–S06 return recording, or separate pre-C1 light-device baseline is included.
- The existing whole-master/design comparison material is context only. This report supplies implementation evidence and does **not** claim UI/UX board acceptance.

## Evidence links

- Numbered stills: [01](impl/01_night_cold_loaded_p1.png), [02](impl/02_night_placeholder.png), [03](impl/03_night_page_boundary_gap_peep.png), [04](impl/04_night_live_toggle.png), [05](impl/05_light_regression.png), [light pre-toggle reference](impl/05_light_before_toggle_reference.png).
- Recording evidence: [heavy timeline](impl/rec_heavy.txt), [heavy selected placeholder](impl/rec_heavy_placeholder_f0048.png), [slow timeline](impl/rec_slow1.txt), [slow selected placeholder](impl/rec_slow1_placeholder_f0046.png).
- [Capture log](impl/capture_log.txt), [capture library](impl/capture_lib.sh), [recording driver](impl/record_cold.sh), [gate runner](impl/run_gates.sh).
- [SHA256SUMS](impl/SHA256SUMS).