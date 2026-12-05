# R3 concept selection board — A vs B

Board: fresh GLM 5.4 (author ≠ reviewer, design acceptance authority). Attempt 2 (attempt 1, `exec-b3798adb`, aborted harness-side with no output).
Read-only on everything except this report and `docs/fdroid/concepts/r3/board/`. No fastlane, product or git writes.

## 1. Verdict

**CHANGES_REQUIRED — neither direction is selected. Production is not authorised.**

- The one criterion both concepts exist to satisfy fails in both: at 48 px neither icon reads as "sign a document" (P1, A-1 and B-1).
- **Rework basis: Direction A** (document + signature + pen). Its metaphor is right, its artwork is wrong: the stroke is an angular zig-zag, the pen is invisible at 48 px, there are 4–5 shapes instead of 3, and the sheet is outside the adaptive safe zone.
- **Direction B is not selected and is not asked back.** Its core cue (check-mark) delivers exactly the "task / verification badge" reading the README pre-registered; there is no document cue at all.
- No P0. Provenance, licences and styleframe authenticity check out.
- This pass leaves open P1 findings, so it counts as **failed review pass 1** for the R3 concept.

## 2. Inputs and method

Read: `COMPLIANCE_CHECK_R3.md`, `concepts/r3/README.md`, both `concept.md`, both `icon.svg`, all eight PNGs viewed at native size.
Measured with `board/measure.py` (output `board/MEASUREMENTS.json`); evidence sheets built with `board/compose.py`; hashes in `board/SHA256SUMS`; input hashes in `MEASUREMENTS.json → inputs_sha256`.
Adaptive-icon geometry on the 512 canvas (108 dp basis): 66 dp safe circle r = 156.4 px, 72 dp visible square 85–427 px, visible circle r = 170.7 px.
Type sizes derived from glyph-run heights with DejaVu Sans metrics (ascender 0.760 em, x-height 0.547 em).

| Sheet | Content |
|---|---|
| `01_icon512_A_B_native.png` | icons, whole image, 512 px native, A \| B |
| `02_icon48_A_B_native.png` | icons at native 48 px, light and dark list background |
| `03_icon48_A_B_x8_nearest.png`, `icon48_pixelmaps.txt` | 48 px pixels blown up / as text |
| `04_…`, `05_featureGraphic_…` | feature graphics, whole image, 1024×500 native, side by side and stacked |
| `06_styleframe_A_B_native.png` | styleframes, whole image, 864×1920 native, A \| B |
| `07_icon_safezone_overlay_A_B.png` | safe-zone / visible-area overlay on the 512 artwork |
| `08_icon_launcher_mask_simulation.png` | 48/96/144 px as-is and through circle and rounded masks (illustrative) |
| `09_feature_at_360dp_display_width.png` | feature graphics at 1080 px (3x) and 360 px (1x) with 12/14/16 dp reference text |

## 3. Judgement matrix

| Criterion (brief) | A — Signed Sheet + Pen | B — Signature-Check Medallion |
|---|---|---|
| (1) reads "sign a document" at 48 px | **FAIL** — white card with a yellow "M"/crown zig-zag and a dark speck; no pen recognisable | **FAIL** — teal disc with white "M" and a check: task / "verified" badge, no document |
| (1) not match / thermometer / stick+ball | pass (wedge + amber ball is adjacent to the class, A-4) | pass |
| (1) clear silhouette | pass — sheet on teal 8.42:1 | pass — disc on navy 6.91:1 |
| (1) adaptive safe zone | **FAIL** — 34 % of the sheet, 85 % of the dot and the nib tip outside the safe circle; silhouette changes under masks | pass with P2 — zig-zag inside; check tip 11 px outside the safe circle, 3 px inside the visible circle |
| (1) max 3 main shapes | **FAIL** — 4 colour components / 5 SVG elements | pass — 3 (disc, zig-zag, check knockout) |
| (2) feature graphic | pass with P2 — hierarchy, balance and icon size fine; third line is 9.7 dp at 360 dp | same |
| (3) styleframe | authenticity pass (MAD 0.0 vs custody-pinned capture); composition not designed (P2) | same |
| (4) compliance / provenance | pass, no P0; `concept.md` claims partly false (P2) | pass, no P0; `concept.md` claims partly false (P2) |

Severity: P0 legal/compliance blocker · P1 must be fixed before selection · P2 must be fixed before production acceptance · P3 improvement.

## 4. Findings

### Direction A

- **A-1 (P1) — the "signature" is an angular zig-zag, not handwriting.** `icon.svg`: `<polyline points="150,270 200,230 235,300 280,240 330,290">`, four straight segments, two equal peaks, no curve. At 48 px it is an "M"/crown of 24 × 8 px (`icon48_pixelmaps.txt` rows 21–28; sheets 02/03). On a white card the reading is "chart / crown / mountain photo", not "signed".
- **A-2 (P1) — more than three main shapes; the pen does not exist at 48 px.** The SVG has five elements: sheet `rect`, zig-zag `polyline`, underline `line`, nib `polygon`, and an amber `circle r=14` that `concept.md` never mentions. At 48 px: nib = 14 dark pixels in a 6 × 5 px area (rows 32–36), dot = 2 × 2 px, underline = a 1–2 row blended smear (rows 31–32). `concept.md` calls the stroke "the highest-contrast, thickest element"; measured on paper it is the lowest: amber 1.79:1 vs ink 14.64:1.
- **A-3 (P1) — adaptive safe zone violated although `concept.md` claims "inside the adaptive-icon safe zone".** Sheet: 33,985 of 99,553 px outside the safe circle, 23,804 px outside the visible circle (max r 228.6 px). Nib: 855 px outside the safe circle, 460 px outside the visible circle. Dot: 558 of 657 px outside the safe circle. Consequence (sheet 08): under a circle mask the teal disappears and the icon becomes a white disc; under a rounded mask the nib and dot are cut.
- **A-4 (P2) — nib is a wedge plus an amber ball touching the sheet edge.** The navy (`#102A43`) has 1.74:1 against the teal background, so the nib merges with the background where it leaves the sheet (row 32, col 33–34). "Wedge + ball" sits next to the forbidden stick+ball reading.

### Direction B

- **B-1 (P1) — no document cue; reads as a task / verification badge.** White angular zig-zag (`<polyline points="140,300 190,180 230,330 290,200 350,290">`, 20 × 16 px at 48 px) plus a check-mark. Reading at 48 px: "M ✓" — to-do, approved, health-check. The README risk "check may read 'task app' without sheet cue" is confirmed.
- **B-2 (P2) — check tip outside the safe zone.** Tip at r = 167.8 px (safe circle 156.4 px, visible circle 170.7 px): clipped by a circle mask at the tip (sheet 08, 144 px). White zig-zag on disc: 2.33:1.
- **B-3 (P3) — disc exceeds the visible viewport** (r = 190 px vs 170.7 px), so the navy background never appears under a mask. Acceptable as full bleed, but the square listing icon and the masked icon then differ in colour.

### Both directions

- **F-1 (P2) — third feature line is microtext at display size.** "No account. No cloud. Free software." is 27.6 px type (21 px ascender height, `bbox [422,335,931,355]`): 9.7 dp on a 360 dp-wide view, 11.1 dp on 411 dp, x-height 5.3 dp — below the 12 dp floor, against the README's "no microtext". Contrast is fine (A 4.66:1, B 8.93:1). At 34 px the present copy no longer fits (would end at x ≈ 1049).
- **S-1 (P2) — styleframes define no screenshot style.** Both are raw full-screen captures including status bar and 3-button navigation bar, lorem ipsum body text and the internal fixture title "PDF Signer Fixture - Multipage"; clocks differ (A 9:41, B 8:53); A's ink is two straight strokes, B's page is unsigned. Authenticity is proven: A = LANCZOS resize of `reports/t14fr17/e2e/s3_01_after_done.png`, B = of `s1_01_open.png`, MAD 0.0 / max 0.0, sources verified against `SHA256SUMS`. No "SAMPLE / FICTIONAL" marking as required by the compliance check for the final set.
- **D-1 (P2) — `concept.md` texts do not describe the artwork.** A: "signature swoosh" (it is a polyline), "three main shapes" (five elements), "inside the adaptive-icon safe zone" (false, A-3), "highest-contrast" stroke (false, A-2). B: "flowing white signature S-curve" (it is a polyline), "safe-zone compliant" (B-2).
- **F-2 (P3) — the icon tile is invisible in the banner** (icon background = banner background), so the banner shows a floating sheet/disc rather than the store icon. Acceptable; keep it consistent with the final icon.

### Passed without findings

Dimensions and formats (512², 1024×500, 864×1920, PNG, no text/EXIF chunks); `icon.png` reproduces the SVG geometry exactly (foreground bbox = SVG coordinates); `icon_48.png` is an exact LANCZOS downscale of `icon.png` (MAD 0.0); banner icon occupies a 300 px square at (71,101)–(370,400), glyph 219 / 224 px tall (44–45 % of height, not tiny); banner content centred within −4 / +23 px, margins 70 / 78 px left/right; headline 82 px (white, 8.42:1 / 16.13:1), subline 38 px `#DCE6EB` (6.64:1 / 12.72:1); accent rule 301 × 13 px at (70,392), 4.69:1 / 6.91:1; no nested cards; copy matches shipped features; DejaVu licence note filed; no brands, seals, IBAN/BIC or real signatures.

## 5. Binding criteria for the resubmission and for production

These apply to the reworked Direction A and to everything that later goes into `fastlane/`. The next board checks them at actual display sizes.

### 5.1 Icon (IC)

- **IC-1 Metaphor and count.** Sheet + one handwritten signature stroke + pen. Main shapes ≤ 3, counted as foreground colour components plus enclosed background-colour regions on the 512 render (`measure.py`). No dots, rules or other decoration.
- **IC-2 Signature stroke.** A smooth asymmetric curve (SVG path with cubic Béziers, at least two curve segments, at least one loop or S-turn). No `<polyline>`, no symmetric zig-zag, no reducible letterform. Stroke width ≥ 32 px at 512; stroke bounding width ≥ 160 px.
- **IC-3 Pen.** Length ≥ 150 px and body width ≥ 32 px at 512 (14 × 3 px at 48). Every shape meant to be recognised must reach these minimum dimensions at 48 px.
- **IC-4 Safe zone.** Signature stroke and pen entirely inside the safe circle (r ≤ 156 px at 512). The sheet may reach the visible square (85–427 px) but keeps ≥ 8 px distance from its edge. Rendered through a circle and a rounded mask (method of sheet 08) the icon must still read as a signed sheet, with no clipped pen or stroke.
- **IC-5 Contrast.** Every meaningful shape ≥ 3.0:1 against each colour it touches, measured on the 512 render. Navy ink only on paper, never on teal (1.74:1).
- **IC-6 Colour tokens (approved).** Background `#0B5563` · paper `#FFFFFF` · ink `#102A43` · accent on background `#FFB300` (banner rule; 4.69:1) · accent on paper: an amber/orange with ≥ 3.0:1 on white — `#FFB300` is 1.79:1 and is not accepted on paper (reference candidate `#E65100`, 3.79:1; final value to be measured).
- **IC-7 Reading test.** At 48 px, without the app name, the reading contains "sign / signature / pen" and "document / page", and none of: match, thermometer, stick+ball, letter M/W, pulse/heartbeat, crown, mountain, chart, task/checkbox.
- **IC-8 Files.** `icon.svg` (source of truth), `icon.png` 512×512 RGB or palette PNG reproducing the SVG geometry, `icon_48.png` and `icon_144.png` as exact LANCZOS downscales (MAD 0.0), plus an accurate `concept.md`.

### 5.2 Feature graphic (FG)

- **FG-1** `featureGraphic.png` 1024×500 RGB PNG, background = icon background token.
- **FG-2 Layout (pinned as measured).** Final icon artwork embedded at 300 × 300 px, square (71,101)–(370,400); accent rule 301 × 13 px at (70,392), accent-on-background token; text column starts at x = 422–427, right margin ≥ 78 px; no other graphics, no nested cards.
- **FG-3 Typography.** DejaVu Sans (Bold headline, regular lines), licence note retained. Headline "PDF Signer" 82 px white at top y = 164. Line 2 "Fill forms. Sign offline." ≥ 38 px in `#DCE6EB`. Line 3 optional, ≥ 34 px (≥ 12 dp at 360 dp view width) in `#B4C3CD`, shortened to fit inside the right margin (for example "No account. No cloud."); otherwise dropped.
- **FG-4 Contrast.** Every text ≥ 4.5:1 against the background after downscaling to 1080 px width.
- **FG-5 Copy.** Only the approved truthful lines; no further claims.

### 5.3 Screenshots (SS)

- **SS-1** Four or five PNGs 864×1920, each an exact LANCZOS resize of a 1236×2748 capture from emulator-5560 running the release APK (MAD 0.0 against a custody-pinned source). No compositing, no page-viewport replacement, no synthetic ink, no drawn controls or captions.
- **SS-2 Form.** A clearly fictional form opened through the in-app SAF picker, visibly marked "SAMPLE / FICTIONAL", invalid IBAN/BIC, no real institution, no lorem ipsum, no internal fixture wording.
- **SS-3 Story.** 1 form opened with its fields visible · 2 Pen active with a real multi-stroke signature in progress · 3 signature placed on the signature line after Done · 4 export/share result · 5 dark mode with the signed page. Drop 4 if only four shots are produced.
- **SS-4 Consistency.** One session; identical clock, zoom and page position in every shot; status and navigation bars either kept in all or cropped identically in all.
- **SS-5** Form filling, pen and export must be operations the shipped app really performs (AcroForm filling, velocity-sensitive pen, saved signature, free text, multi-page, export/share).

## 6. Acceptance procedure for the resubmission

1. Reworked set in a new folder with the same file set plus `icon_144.png`; the r3 originals stay as evidence.
2. Recommended pre-check before a board is convened: the vision seat describes `icon_48.png` blind. If "sign / signature / pen" is absent or a forbidden reading appears, do not convene.
3. Fresh GLM 5.4 board (author ≠ reviewer) reruns `measure.py` and `compose.py` and judges sheets 01–09 at native sizes. Selection requires zero open P0/P1.
4. A second pass with open P1 findings escalates to the Kimi K3.1 Pro seat under the loop rule.

## 7. Open questions

- **OQ-1** Which mask, if any, the current F-Droid client applies to `icon.png`, and the exact view width of the banner in the client (assumed 360–411 dp here). Affects the weight of A-3 and F-1, not their existence.
- **OQ-2** Whether the R3 store icon is also meant to become the app's launcher icon. The compliance check authorises no app change, so this board treated the safe zone as a brief criterion only.
- **OQ-3** Authorship of `icon.svg` is self-declared; inspection found geometric primitives only, no third-party art.

## 8. Log

- `board/BOARD_LOG.txt` — start and end lines with attempt ID and UTC.
- Evidence hashes: `board/SHA256SUMS`.
