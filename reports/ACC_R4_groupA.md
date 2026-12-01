# ACC R4 — Group A (new masters S04c, S07a) — UI/UX acceptance, iteration 1

- Board: UI/UX acceptance, China-GLM5.4, fresh instance; render author = implementation lanes (author ≠ reviewer).
- Method: whole-screen side-by-side (left = master SVG raster, right = composed render), 412 dp → 494 px panel (1.2 px/dp);
  element bounding boxes + colour samples measured with PIL/numpy on the sheets; zoom crops + per-pixel diff heat maps inspected.
- Sheets: `artifacts/acc_r4/sheets/side_S04c_{light,dark}.png` (sha256 6364fc32a4bd1b37… / 424dbd81d91d8578…),
  `side_S07_{light,dark}.png` (dac994b42dfcda5e… / be86c2c87d610660…). 2026-12-01 06:52 UTC.

| Screen | Light | Dark |
|---|---|---|
| S04c signature recapture | **ACCEPT** | **ACCEPT** |
| S07a export sheet | **REQUIRED_CHANGES** | **REQUIRED_CHANGES** |

## S04c — ACCEPT (light + dark)
- Composition: top bar back arrow (29,53)-(47,61) identical L/R, overflow dots (453,52)-(458,57) identical, no share icon, no colour band,
  no bottom bar; scrim over app bar #A8A4AA / page card #ADADAD / page lines #89858D on both sides (light); #141216 / #1D1C21 / #322F36 (dark).
- Sheet: top edge row 361 both, 28 dp corner radius reads identically, sheet colour #F7F2FA (light) / #1D1B20 (dark) L = R; handle 39×5 px at (228,374) L / (227,374) R.
- Title "Your signature" 154×23 px at (29,402) L / (29,403) R; same type, weight, hierarchy.
- Dotted box: dash stroke bbox L (28,436)-(465,652), R (29,438)-(464,652); purple 8/6 dp dash rhythm and 12 dp corners read the same in zoom;
  fill #FFFFFF (light) / #2B2930 (dark) L = R; saved-ink stroke L (83,499)-(420,617), R (82,500)-(420,618) — same wave, blue ink, 1 px shift.
- Hint "Saved signature, shown as placed. Replace it below." L (29,673)-(358,686), R (29,674)-(359,687) — same string, same slot.
- Pills: "Capture new" outlined L (28,702)-(240,761) 213×60, R (28,704)-(239,761) 212×58; "Place on page" filled L (255,704)-(464,759), R (255,705)-(463,760);
  primary #6750A4 fill + white label (light), lavender fill + dark label (dark), outlined pill keeps grey outline + purple label on both. Action shapes and roles match.
- Note "Capturing a new signature replaces the one above." L (29,790)-(349,804), R (29,792)-(350,806) — same string, 2 px (≈1.7 dp) lower.
- Whole-panel diff 3.0 % / 3.1 % of pixels, confined to glyph anti-aliasing (SVG raster vs Compose text), stroke and pill edges — no structural or colour-role delta.
- Exempt: master's home indicator (183,1083)-(310,1085) has no counterpart in the render — master marks rows 892–916 as "system gesture inset: exempt surface".

## S07a — REQUIRED_CHANGES (light + dark), one root cause
- **F1 (both variants): caption is the superseded S07 wording.** Left reads "Save writes the PDF file. Share opens the share sheet."
  Right reads "Saves to device and opens the system share sheet." (confirmed at 2× zoom, light and dark). String ref:
  `ui/src/main/res/values/strings.xml:87` `ps_dialog_export_caption` = "Saves to device and opens the system share sheet." (old
  `docs/design/S07_export_share_light.svg:37`), not the accepted S07a caption (`docs/design/S07a_export_share_light.svg:39`).
  Measured: caption glyph run L (62,679)-(431,694) 370 px wide vs R (70,679)-(422,693) 353 px — different string, same slot/size/colour.
  Fix: replace the string value (also any `values-*` copies — none exist today) and re-render S07 light + dark.
- Everything else matches the accepted S07a: Cancel (outlined) (71,592)-(179,650) L / (71,592)-(178,649) R; Save (filled) (195,594)-(298,648) L / (194,593)-(299,648) R;
  Share... (filled) (316,594)-(421,648) L / (316,593)-(420,648) R → ≈89.3×48 dp each, gaps 15/17 px L vs 15/16 px R (12–14 dp), row (71..422) = 292 dp.
  Title "Export" (73,330)-(140,352) identical; filename field + pencil icon identical (light (74,518)-(419,570) vs (73,517)-(419,570); dark (72,516)-(421,572) both);
  radio rows identical; dialog card (44,289)-(449,756) L vs (43,289)-(449,757) R, #ECE6F0 / #2B2930; "Page 3 of 12" 2 px higher in render (negligible).
- Loop accounting: 1 failed pass for S07 (P1 wording finding; the S07a acceptance hinged on this caption). S04c passes first time.
Verdicts: S04c light ACCEPT · S04c dark ACCEPT · S07a light REQUIRED_CHANGES (F1) · S07a dark REQUIRED_CHANGES (F1).

## S07a — iteration 2 (2026-12-01 07:09 UTC) — ACCEPT (light + dark), F1 closed
- Board: UI/UX acceptance, China-GLM5.4, fresh instance (author ≠ reviewer); same method as iteration 1 (whole-screen side-by-side, PIL/numpy bboxes + colour samples, 3× zoom and full-res crops).
- Sheets: `side_S07_light.png` sha256 4f8cf6668206982f…, `side_S07_dark.png` 354574c678442d3f… (composed 07:04 UTC); left = raster of accepted `S07a_export_share_{light,dark}.svg` (byte-identical to iteration 1), right = fresh `render_S07_*` (a688ffd9c564d30a… / 34e751bedac3b920…); sheet panels = these sources within resampling noise (mean |Δ| ≤ 2/765).
- Custody: fresh render vs iteration-1 render differs in exactly one region, (154,1697)-(1081,1735) px @1236×2748 = the caption line; all other pixels identical → nothing but the caption moved since iteration 1.
- **F1 closed (light + dark):** caption L and R both read "Save writes the PDF file. Share opens the share sheet." (full-res crops `artifacts/acc_r4/zoom/S07it2_*_caption_fullres_*.png`, master top / render bottom).
  String ref `ui/src/main/res/values/strings.xml:87` `ps_dialog_export_caption` = `docs/design/S07a_export_share_{light,dark}.svg:39`; no `values-*` copies exist. Run L (61,678)-(432,694) 372×17 px vs R (61,678)-(431,693) 371×16 px — same slot/size; colour role #49454F (light; R darkest #4B4751) / #CAC4D0 (dark; R brightest #C9C3CF).
- Pills unchanged vs iteration 1 (thr 60): Cancel outlined L (71,591)-(179,651) / R (71,592)-(178,649); Save filled L (193,592)-(301,650) / R (193,592)-(300,649); Share… filled L (314/315,592)-(422,650) / R (314,592)-(421,649) → 108–109 × 58–61 px ≈ 90–91 × 48–51 dp incl. anti-aliased outline;
  gaps 13 px L / 13–14 px R; row L 71..422 = 293 dp, R 71..421 = 292.5 dp (nominal 292 dp). Fill #6750A4 + white label (light) / #D0BCFF + dark label (dark) L = R; Cancel keeps grey outline + purple/lavender label.
- Pill-band non-background masks L vs R: only-L 931 / 693 px, only-R 252 / 163 px (light/dark); ≥ 90 % lie within 1 px of the other mask, the rest (87 px, x 96–180, y 616–651) is "Cancel" glyph anti-aliasing — no shape or role delta.
- Unchanged, L = R: dialog card (44,289)-(449,756) vs (43,289)-(449,757) #ECE6F0 / #2B2930; "Export" (73,330)-(140,353) vs (73,330)-(139,352); field x 71..423 / 71..421, y 515..574 / 515..572 + pencil (382,520)-(424,564) / (382,520)-(422,564); radio rows ± 2 px; "Page 3 of 12" 2 px higher in R (as in iteration 1, negligible).
- Whole-panel diff > 60: 3.05 % (light) / 2.97 % (dark); differing bands = text rows and pill edges only; master's status bar/home indicator (system UI) have no counterpart in the render, as in iteration 1.
- No new delta. Loop accounting: S07a iteration 2 passes → closed (1 failed pass on record).
Verdicts: S07a light ACCEPT · S07a dark ACCEPT.
