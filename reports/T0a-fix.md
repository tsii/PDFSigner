# T0a-fix — fixture repair round (OW-22..27 from RV-S review of T0a)

Branch `lane/t0a-fix` (base: main `cad55fb`, which contains merged T0a `9b462a5` + T2R engine).
Scope: exactly OW-22..27, nothing more.

## Step log
- **2026-11-29T23:14:30Z — attempt T0a-fix-a1:** branch created; intended step: read review verdict + generator source + OW ledger, then implement the six findings. Read: `REVIEW_T0a_fixtures.md`, `GenerateFixtures.kt`, `reports/T0a.md`, OW-22..27. PDFBox 3.0.3 API semantics verified from the official sources jar (repo1.maven.org, kept in /tmp — no FS/cache scans): `PDCheckBox.check()`/`PDRadioButton.setValue()` read the on-state name from the widget `/AP` — the review's "silent no-op" root cause confirmed (missing `/AP` → empty on-name → `/V` = empty name).
- **2026-11-29T23:15–23:21Z — attempt T0a-fix-a2:** implementation of all six items: hand-built deterministic `/AP` normal appearances (checkbox: border / border+ZapfDingbats check "4"; radio: circle / circle+filled dot), `/AP` built BEFORE `check()`/`setValue()`; `/SigFlags 3` via `setSignaturesExist`+`setAppendOnly`; `checkForm()` rewritten to verify appearance presence, `/V`, `/AS`, active-state-resolves-to-non-empty-stream, plus a fill round-trip (uncheck + select "red" → save → reload → verify); `checkCurvedText()` made compression-independent; "6 PDFs" KDoc → 5; "Left of the field: 11 pt." → "Left: 11 pt."; cross-JVM hash log appended by `main()`. Two compile-reds fixed (stream access via `ap.stream`; `toByteArray()` on `PDStream`).
- **2026-11-29T23:22Z — attempt T0a-fix-a3:** first green witness run (`./gradlew --no-daemon run`): form.pdf `fccc885f…`, font-undeclared.pdf `f5d5517e…`, other 3 hashes unchanged; installDist extra JVM (`pid 1809518`) byte-identical; hash log started. `sha256sum -c` green.
- **2026-11-29T23:22–23:37Z — attempt T0a-fix-a4 (render hardening):** independent plain-viewer verification (the task's acceptance criterion: "pick the variant a plain viewer renders correctly"): Ghostscript 10 renders checkbox + radio dot, but poppler 22.12 (pdftoppm) renders NOTHING for the button widgets while rendering the text/choice APs. Systematic bisection (pypdf state dump → 7 single-property variants → hand-crafted minimal PDF → reference render of pdf.js `annotation-button-widget.pdf` → poppler 22.12 `Annot.cc` source): **root cause: PDFBox's COSWriter serializes the `/AP` dict and the `/N` states subdict as indirect objects (`/AP 15 0 R` → `<< /N 16 0 R >>` → `<< states >>`), and poppler 22.12's `AnnotAppearance::getAppearanceStream()` only resolves the `/AS` state name when `/N` is a DIRECT subdictionary — with an indirect `/N` it blindly returns the ref as if it were the stream → `isStream()` false → draws nothing.** Fix: mark `/AP` + `/N` `setDirect(true)` (`COSWriter.writeDictionary` honours `isDirect()`), so widgets serialize as `/AP << /N << /Off n 0 R /Yes m 0 R >> >>`. Re-render: poppler now draws all button widgets (pixel evidence below).
- **2026-11-29T23:38Z — attempt T0a-fix-a5:** regenerated with the direct-dict fix: form.pdf `64b1b1c2…` (final). Process finding: the first "extra JVM" row (23:38:41, `pid 1827575`) was produced by a STALE installDist launcher (pre-fix classes) and overwrote `out/` with superseded bytes — corrected immediately: launcher rebuilt, hash log reset, witness re-run twice (gradle `pid 1833332` + fresh installDist `pid 1833585`), `out/` restored to final bytes, `sha256sum -c` green.
- **2026-11-29T23:40–23:45Z — attempt T0a-fix-a6:** final external verification (all on the shipped bytes): poppler 22.12 + Ghostscript 10 both render checkbox (checked) and both radio kids; pypdf confirms `/SigFlags 3`, no `/NeedAppearances`, `/V`//`/AS` real names, non-empty per-state streams; OW-26 gap = label ends x≈92 vs widget rect x=150 (58 pt clear). Report + commit on `lane/t0a-fix`. No push.

## OW-22 decision — /NeedAppearances deliberately NOT set (absent = false)
Every widget now carries explicit, complete `/AP` normal appearances for all of its states, so even the plainest viewer renders the `/AS` state without regenerating anything. `/NeedAppearances true` would instead ask the viewer to rebuild appearances itself, which plain viewers (and the app under test) may not implement, and would invite compliant viewers to discard the hand-built ones. Absent-`/AP` + `NeedAppearances=true` is the fallback of real-world forms that cannot ship appearances — we can, so we ship them. Evidence this is the right variant: poppler 22.12 (which ignores `NeedAppearances` for rendering) and Ghostscript 10 both render the pre-selected states from `/AP` alone; the only renderer warning in the file is Ghostscript's "field 'Sig' with no AP" — the signature field, which by design has no appearance until signed.

## OW-24 note — curved-text.pdf compression finding
The committed curved-text.pdf content stream was **always** Flate-compressed (`/Filter /FlateDecode`, byte-identical in the pre-fix committed set); the review's "property holds today" refers to the no-font-operators property, not to uncompressed streams. A "no /Filter" witness would have contradicted the generator's own output (PDFBox compresses by default). The hardened witness instead: (a) decodes via `createInputStream()` (decodes any filter → compression-independent), (b) still scans for `Tf/Tj/TJ/TL/Tz/Tm` on the decoded bytes, (c) additionally asserts no `/Font` resources on the page — compression-proof.

## Old → new hash mapping (expected change; 3 of 5 files byte-identical)
| file | old (main, pin `843a84e`/`9b462a5`) | new (lane/t0a-fix) | changed |
|---|---|---|---|
| multipage.pdf | `fce01545e58e2cd1a18c3e48463554ec4e022a816d0d2949ef5e4e0e37ad1da3` | identical | no |
| form.pdf | `e215603a9ef06eb91e6d5a8fe0157b16ce2782efb6635c75b3c7e9ca206d6145` | `64b1b1c296a6c2b6ebbd26560be2206ba39b994c5e6e924244e9a3acfe2a4656` | yes — OW-22 (/AP, /AS, /V), OW-23 (/SigFlags) |
| font-declared.pdf | `599effa5b4771fbb530b4eeac8f00019afc50069ce279077cf225bcf7219fad7` | identical | no |
| font-undeclared.pdf | `aaf199c22e14bbdb4607f4b23f3d80a95984c7c617b368f1eec5519db4457c63` | `f5d5517e49e03b692a657276e0a72adfecb256c94fd4754121b4c85e23fee290` | yes — OW-26 (label) |
| curved-text.pdf | `a9d89dc6319aa2ab26dd4617d3e7296127993bd4090a00bd98bb912fd35af50d` | identical | no |

(Intermediate form.pdf hash `fccc885f…` from attempt a3 was superseded within the same attempt by the poppler-direct-dict fix; no external lane consumed it.)

## Cross-JVM determinism evidence (OW-27)
`reports/T0a_hash_log.md` — two rows from two independent JVM invocations of the FINAL generator revision (`gradlew run`, pid 1833332; installDist launcher, pid 1833585), all five hashes identical and identical to `fixtures/out/sha256sum`. Each run also contains the in-process double-generation comparison. RV-S's own re-run will append a third row.

## Render evidence (final bytes, 100 dpi, dark-pixel counts in widget rects)
| renderer | checkbox (checked) | radio kid "red" (Off) | radio kid "blue" (On) | text field |
|---|---|---|---|---|
| poppler 22.12 `pdftoppm` | 211 px | 119 px | 260 px | 341 px |
| Ghostscript 10 `gs` | 285 px | 170 px | 327 px | 238 px |

## T0a-fix summary (≤25 lines)
**Task T0a-fix — all six RV-S findings closed with evidence (attempt a6, 2026-11-29 ~23:45 UTC).**
- **OW-22 (P2)**: form.pdf checkbox + radio now have real state: hand-built deterministic `/AP` normal appearances (Off/Yes; Off per export value), `/V` (`/Yes`, `/blue`) and per-widget `/AS`; `/AP` built before `check()`/`setValue()` (fixes PDFBox's silent no-op). `checkForm()` now verifies appearance presence + non-empty streams + `/V`//`/AS` + a fill round-trip (set → save → reload → read back + visual state). **/NeedAppearances deliberately absent** — plain viewers render `/AP`+`/AS` without regeneration (decision documented above). Plain-viewer render verified: poppler 22.12 + Ghostscript 10 both draw all three button states (pixel counts above).
- **Poppler 22.12 quirk found and fixed** (relevant for T5/T9 tooling): PDFBox writes `/AP`//`/N` dicts indirect; poppler 22.12 resolves `/AS` only against a DIRECT `/N` subdict. Fix: `setDirect(true)` on both dicts (code comment + this report document it; source evidence: poppler 22.12 `Annot.cc::AnnotAppearance::getAppearanceStream`).
- **OW-23**: AcroForm `/SigFlags 3` (SignaturesExist | AppendOnly); asserted in `checkForm()`.
- **OW-24**: `checkCurvedText()` compression-independent: decodes any `/Filter` first, operator scan on decoded bytes, plus no-`/Font`-resources assertion. Noted: the stream was always Flate-compressed (review P3-2's "holds today" = no-font-operators, not raw bytes).
- **OW-25**: KDoc "Generates 6 PDFs" → "Generates 5 PDFs (ruling A)".
- **OW-26**: "Left of the field: 11 pt." → "Left: 11 pt." — run now ends x≈92, widget rect starts x=150 (58 pt gap; was ~11 pt overlap).
- **OW-27**: `reports/T0a_hash_log.md` persisted (2 cross-JVM rows, identical hashes; generator appends one row per invocation).
- Determinism re-witnessed: double generation + hash comparison + extra independent JVM (installDist) — all green; `fixtures/out/sha256sum` updated, `sha256sum -c` 5×OK. Old→new hash mapping above (form.pdf + font-undeclared.pdf changed, other 3 byte-identical).
- Commit on `lane/t0a-fix`: "T0a-fix: stateful fields + review findings closed". No push. RV-S to re-verify.
