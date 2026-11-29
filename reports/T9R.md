# T9R — Export spike (flatten + editable form) on the adopted pdfbox-android port

**Task:** T9R — atomic SPIKE (not full T9): prove the two §F5 export paths on the port
(`com.tom-roush:pdfbox-android:2.0.27.0`, adopted by T2R at `3d51301`), record exact API
calls and pitfalls, produce the export matrix evidence, feed forward to T9/T5/T6.
**Branch:** `lane/t9r-spike` (based on `lane/t2r-port` @ `3d51301`). Worktree `wt/export`.
**Verdict: BOTH PATHS PROVEN** — 13/13 spike tests + 29/29 full JVM battery green.
JVM tier (T2R established JVM/ART parity for this engine path; T9 must run its battery
on ART per the same pattern). No advisory seat consulted (no operator questions arose).

## Step log (T9R-aN | UTC | action | result)

| ts | attempt | step | result |
|---|---|---|---|
| 23:07 | T9R-a1 | First step-log line written BEFORE background reading (per task rule) | ok |
| 23:09 | T9R-a1 | Background reading done: T2R report (quirks + battery), `core/pdfbox/` seam + fixtures, frozen contract `Exporter`/`DocState` (+ FieldValue/InkStroke/FreeTextItem/Geometry/SignaturePlacement), DUTY_LEDGER D-F5-export-flat/form, OW-1/OW-2/OW-17 (main `docs/OWED_ITEMS.md`), PROJECT_DESCRIPTION §F4/F5 | ok |
| 23:10 | T9R-a1 | **Fixture steer adopted**: authoritative T0a set (`fixtures/out/`, main `9b462a5`) copied into this worktree, `sha256sum -c` green (custody pins asserted in tests). RV-S **P2-1 caveat honoured**: `form.pdf` checkbox+radio are STATE-LESS (no /AP, no /AS, no on-state names) → NOT used for checkbox/radio appearance rows; those rows use PortForms, TestPdfs.acroFormAllTypes and a new text-marker fixture | ok |
| 23:14 | T9R-a2 | Spike artifacts written: `T0aFixtures` (walk-up loader + sha256 pins), `SpikeForms` (marker-radio: on/off states carry `(ON-x)/(OFF-x)` text so text extraction proves WHICH state flatten bakes), `StubDocStateExporter` (spike-grade DocState→PDF exporter, test sources), `ExportSpikeTest` (13 tests) | ok |
| 23:15 | T9R-a3 | Gradle iteration 1 (backpressure: single build in this tree): SDK `local.properties` (documented pattern, git-ignored) + `tools/pdfbox_port_assets.sh` rerun in this worktree (AAR sha256 `30277f8…` pinned, 113 assets). **Compile-probe finding: the port has NO `PDAnnotationInk` class** → ink annotations built from raw COS | ok |
| 23:19 | T9R-a3 | Iteration 2 (runtime evidence): PDFTextStripper needs a shim `Path(Path)` copy-constructor (port's `PDGraphicsState.intersectClippingPath` calls it) — shim extended; `multipage.pdf` has NO AcroForm → stub made form-nullable (NPE otherwise); TestPdfs radio AP states were under **/D (down), not /N (normal)** → `setValue("Red")` threw `IllegalArgumentException` — fixture corrected to /N + /AS /Red (trap recorded for T5) | ok |
| 23:22 | T9R-a4 | Iteration 3: empirical pinning — flatten bakes 5 XObjects on filled PortForms (text+3 radio kids+combo; **checkbox skipped: check() generates NO /AP on a state-less checkbox**); NeedAppearances=true blocks appearance generation (headline trap); remedy probe added | ok |
| 23:24 | T9R-a5 | **13/13 spike tests green; full JVM battery 29/29 green** (`:pdfbox:testDebugUnitTest`, T2R's 16 + spike 13). Report finalized; commit on lane/t9r-spike. No push (merged/reconciled after T3R lands) | done |

## Exact API record (what T9 builds on)

| Operation | Call (2.x port) | Pitfall |
|---|---|---|
| Fill text | `PDTextField.setValue(String)` | generates /AP from /DA + /DR — but ONLY if `NeedAppearances` is false (headline trap below) |
| Fill checkbox | `PDCheckBox.check()` / `unCheck()` | sets /V (readable as `isChecked`) but generates **NO appearance if the widget has no pre-existing /AP /N state dict** → invisible after flatten (remedy below) |
| Fill radio | `PDRadioButton.setValue(onValue)` | sets kid /AS (selected + Off on others). Throws `IllegalArgumentException` (a RuntimeException!) if onValue is not an on-state. **Silent no-op** on state-less kid radios (form.pdf `colour`): accepted, /V stays empty |
| Fill dropdown | `PDComboBox.setValue(option)` | option must be in /Opt; stored as a LIST — read back via `getValue()` (list) NOT `valueAsString` (`"[France]"` bracket format, T2R quirk confirmed) |
| Field lookup | `PDAcroForm.getField(fqn)` | matches FULLY qualified name — DocState keys are exactly that |
| Flatten | `PDAcroForm.flatten()` | bakes each widget's CURRENT appearance (resolved via /AS→/N state), NOT the field /V. Widgets without a resolvable appearance are REMOVED but bake nothing. Also removes read-only fields (Ff 132 signature included). Output keeps an empty /AcroForm dict with NeedAppearances cleared |
| Baked form | page `/Resources` Form XObjects via `/Do` | re-read proof: 0 fields, 0 widget annotations, values extractable via `PDFTextStripper` |
| Editable export | fill + save; exporter must `setNeedAppearances(false)` | stale `true` asks viewers to regenerate appearances (Android viewers often don't → blank) |
| Ink (editable) | raw COS `/Ink` annotation + hand-built /AP | port has **no `PDAnnotationInk`** (compile probe) and **no annotation appearance generator**; /InkList points are PAGE user-space and round-trip exactly |
| Free text (editable) | raw COS `/FreeText` + /Contents + /DA + hand-built /AP | port has **no `PDAnnotationFreeText`** (runtime probe) |
| Ink/text (flattened) | `PDPageContentStream(doc, page, AppendMode.APPEND, true)` | /Contents becomes a stream array; a PDF stroke has ONE width → variable-width needs per-segment strokes (stub) or a filled polygon (recommended, T4b width curve) |
| Text extraction | `PDFTextStripper` (present in port) | JVM tier needs the shim `Path(Path)` copy-ctor; annotation /APs are NOT page content (differential proof of flattening) |
| No-AcroForm docs | `documentCatalog.acroForm` is null | export must work (ink/free-text only) — stub rejects fieldValues on such docs with `ExportException` |

## Headline findings (hard cases)

1. **THE NeedAppearances trap is engine-side too:** with `NeedAppearances=true` left set
   (as third-party forms often carry), the port's fill setters **skip appearance
   generation** (evidence: `flag=true after fill: text /AP=false`). A flattened export
   then bakes **NOTHING** — all values silently lost (`"Ada Lovelace" in text` false).
   **Remedy (proven green): clear the flag BEFORE filling** (`setNeedAppearances(false)`);
   after that, flatten bakes normally. The exporter must clear it in BOTH modes (editable
   output flag observed `false` after stub clear).
2. **Flatten bakes the current appearance state, not the value:** SpikeForms marker radio —
   `/V=Blue` + kid `/AS=Blue` (value written without appearance regeneration, the
   third-party path) → flattened output contains `ON-Blue` and `OFF-Red`, not `ON-Red`/
   `OFF-Blue`. Stale-`/AS` variant: `/V=Blue` but kids `/AS=Off` → output has `OFF-Blue`:
   **the value is invisible in the flat PDF**. T9 must ensure fills go through the
   appearance-generating setters (or set /AS itself).
3. **Checkbox silent-loss trap:** `check()` on a checkbox WITHOUT a pre-existing /AP /N
   state dict records `/V=true` but generates **no appearance** (`/AP=false /AS=null`,
   consistent across PortForms, TestPdfs and form.pdf) → **flatten bakes nothing — the
   checked state silently vanishes from the flat output** (no 14×14 XObject; extraction
   shows no check glyph). **Remedy (probe green): pre-build `/AP /N << /Yes <on> /Off <off> >>`
   before `check()`** → engine sets `/AS=Yes`, keeps the provided streams, and flatten bakes
   them (extracted `CHECKED`). This is the structure T5/T9 must synthesize for state-less
   checkboxes.
4. **Radio kid semantics:** `setValue("Green")` sets /AS on ALL kids (selected→on,
   others→Off) → flatten bakes all kid widgets (PortForms: 3× 6×6 XObjects; unselected
   kids' visible Off appearances — e.g. border dots — are preserved in the flat output).
   A single-widget radio with pre-existing /N states keeps its streams (`setValue("Red")`
   baked the fixture's original 5×5 on-dot, BBox evidence). Radios whose states sit under
   **/D (down) instead of /N (normal)** (TestPdfs as authored, a real-world authoring
   quirk) are unfillable — `PDButton.checkValue` throws `IllegalArgumentException: value
   'Red' is not a valid option … valid values are: [] and Off`; READ still works via /V.
5. **Read-only signature field is dropped by flatten** (form.pdf `signature`, Ff 132:
   leftover page annotations after flatten = `[]`) — "final document" semantics, but T9
   must decide UX knowingly; in editable mode the Sig field stays real and unsigned.
6. **Port surface gaps:** no `PDAnnotationInk`, no `PDAnnotationFreeText` (probes; ink +
   free text annotations are raw-COS constructs), no annotation appearance generator →
   T9 hand-builds /AP streams (pattern in `StubDocStateExporter`). `PDFTextStripper`
   exists and processes baked Form XObjects.

## Export matrix (mode × field type × re-read result; fixture per row)

| Field type | FLATTENED_FINAL re-read | PREFILLED_EDITABLE_FORM re-read | Fixture(s) |
|---|---|---|---|
| Text | 0 fields, 0 widgets; value baked as page Form XObject, extractable (`Ada Lovelace`) | field real; `valueAsString` = value; generated /AP present | PortForms, TestPdfs, **form.pdf** (T0a) |
| Checkbox, /AP states pre-built (remedy) | checked appearance BAKED (extraction shows the caption) | `isChecked=true` persists | remedy probe (PortForms + pre-built /N) |
| Checkbox, state-less (RV-S P2-1) | **SILENTLY LOST** — /V set, no /AP, flatten bakes nothing | `isChecked=true` persists but renders blank (no /AP) | PortForms Agreed, TestPdfs Agreed, form.pdf subscribe |
| Radio, kids with /N states | selected kid's ON state + unselected kids' OFF states baked (marker proof `ON-Blue`/`OFF-Red`; stale-AS trap → OFF baked, value invisible) | `valueAsString` = onValue; selected kid /AS set | SpikeForms (markers), PortForms, TestPdfs (after /D→/N fix) |
| Radio, state-less kids | nothing to bake (`setValue` silent no-op) | silent no-op — /V stays empty | form.pdf colour |
| Dropdown (combo) | value baked, extractable (`Mrs`, `France`) | `getValue()` = `[France]` (LIST); **`valueAsString` = `[France]`** (bracket quirk) | PortForms, TestPdfs, form.pdf |
| Signature field | field + widget REMOVED by flatten (even Ff 132 read-only); nothing baked | stays real `PDSignatureField`, unsigned | PortForms, TestPdfs, form.pdf |
| Ink stroke | baked into page content (APPEND → /Contents array; stroke ops) | /Ink annotation; /InkList page-user-space points round-trip EXACTLY; hand-built /AP | stub DocState on form.pdf + multipage.pdf (page routing p1/p3 proven) |
| Free text | baked, extractable (`Baked free text`) | /FreeText annotation; /Contents + /DA round-trip; hand-built /AP | stub DocState on form.pdf + multipage.pdf |
| (document without AcroForm) | works (ink/text only; no fields to bake) | works | multipage.pdf |

NeedAppearances row (cross-cutting): flag=true at fill → BOTH modes lose visible output
(flat bakes nothing; editable relies on viewer regeneration) — exporter clears it
pre-fill; editable output flag verified `false`.

## Feed-forward

**T9 (what to build — the stub `StubDocStateExporter` is the skeleton, test sources):**
1. Promote the stub into the real `Exporter` on the `:pdfbox` seam: load bytes via
   `PdfBoxDocumentSource`, then clear NeedAppearances → map `FieldValue` → setters
   (`IOException` AND `IllegalArgumentException` → `ExportException`) → mode branch
   (annotations vs `PDPageContentStream` APPEND) → `flatten()` for mode 1.
2. **Pre-fill widget audit:** every `Checkbox(true)`/`Radio(onValue)` whose widget lacks
   a resolvable appearance must get synthesized /AP /N on/off states first (remedy
   pattern, probe-green) — else the flat export silently drops it. Before `flatten()`,
   verify each filled field's widget has a normal appearance; surface a fallback
   (manual text bake) or `ExportException` instead of silent loss.
3. **OW-2 (contract):** extend `Exporter.export(uri, state, mode)` with a signature-store
   handle (or documented hand-over) — `SignaturePlacement` cannot render without it; the
   stub rejects placements outright. **OW-1:** pin the natural-size definition first
   (scale semantics needed to bake placements).
4. Ink: per-point widths do NOT live in /InkList (geometry round-trips, widths don't) —
   bake widths into the hand-built /AP (per-segment stroke now; filled polygon from
   T4b's width curve recommended for joints) and keep widths in session state for re-edit.
5. No-AcroForm documents must export (form-nullable path); DocState vs document page
   count must be reconciled at the DocumentSource level.
6. Run the export battery on ART (T2R parity pattern: same battery JVM + androidTest).

**T5 (fill API pitfalls):**
- Clear `NeedAppearances` BEFORE any fill (headline trap #1).
- Detect state-less widgets BEFORE offering interaction: checkbox without /AP /N →
  synthesize on/off states (remedy), radio kids without /AP /N → synthesize kid states
  from /Opt export values, else `setValue` no-ops silently (form.pdf `colour`) or throws
  `IllegalArgumentException` (catch RuntimeException, not just IOException).
- Read combo values via `getValue()` (list), never `valueAsString` (`[France]`).
- Key `DocState.fieldValues` by `getFullyQualifiedName()` (getField matches FQN).
- Third-party quirk to detect: appearance states under /D instead of /N make a radio
  unfillable though readable; TestPdfs was corrected (was /D) — consider a read-only
  warning path.

**T6 (OW-17, resource-name → face at export time):** the /DA string names a font by its
RESOURCE name (`Helv`, `ZaDb`); the face is resolved by `COSName` lookup in the AcroForm
/DR font dict: `acroForm.defaultResources.getFont(name)` → `PDFont` (standard-14 =
`PDType1Font` constants in the port). Export-time consequences proven here: (a) a /DA
name missing from /DR (form.pdf `subscribe`: DA=/ZaDb, DR has only F1/F2) leaves the
widget appearance-less — generation silently produces nothing; (b) once a /N state
stream exists, `check()` does NOT regenerate it (remedy kept our hand-built caption) —
generation is lazy/absent for caption appearance, so T6's stage-2/3 face resolution is
LOAD-BEARING for anything T9 synthesizes; (c) for baked free text the exporter must put
the resolved face into the target resources under a name (stub: `Helv`→Helvetica Type1
in AP resources and `PDPageContentStream.setFont`). T6 stage 2/3 should therefore
return the mapped FACE alongside the raw /DA name (OW-17's /DR→face map).

## Owed items

- OW-1: not closed (needs T8/T9 pinning; spike consumed the constraint, export cannot
  bake placements without it — see feed-forward T9 #3).
- OW-2: not closed; spike evidence strengthens the need (stub's explicit rejection is
  the documented out-of-band gap).
- OW-17: advanced — the export-side mapping pattern is now evidenced (feed-forward T6);
  closure stays with T6 stages 2-3.
- New: shim `Path(Path)` copy-constructor added (test-only surface, T2R seam extension).
- New: TestPdfs radio `/D`→`/N` correction (fixture seam touch; the /D form is recorded
  as a third-party trap, not deleted from the knowledge base).

## Summary (≤25 lines)

1. **Both §F5 export paths PROVEN on the adopted port** (`com.tom-roush:pdfbox-android:2.0.27.0`), JVM tier on the T2R parity pattern: 13/13 spike tests + 29/29 full `:pdfbox:testDebugUnitTest` battery green; ART rerun of the export battery booked for T9.
2. **Flattened path:** `PDAcroForm.flatten()` bakes each widget's CURRENT appearance state (/AS-resolved /N) into page Form XObjects (`/Do`); re-read: 0 fields, 0 widgets, values extractable via `PDFTextStripper`; read-only signature fields are removed too; widgets without resolvable appearance are removed but bake NOTHING.
3. **Headline trap (engine-side NeedAppearances):** flag=true at fill time → setters skip appearance generation → flatten bakes NOTHING (all values lost). Remedy proven: `setNeedAppearances(false)` BEFORE filling (stub does; editable output flag verified false).
4. **Checkbox silent-loss trap:** `check()` on a state-less checkbox records /V but no /AP → checked state VANISHES in the flat output (consistent on 3 fixtures). Remedy probe green: pre-build `/AP /N << /Yes… /Off… >>` → engine sets /AS=Yes, keeps provided streams, flatten bakes them.
5. **Radio:** setValue sets /AS on all kids (on + Off) → all kid appearances bake (visible Off borders preserved); stale-/AS variant proves flatten reads state, not /V (value invisible); state-less kid radios no-op silently; states under /D (authoring quirk, was in TestPdfs) make setValue throw IllegalArgumentException — fixture corrected to /N.
6. **Editable path:** fields stay real and re-readable incl. signature field; PDChoice quirk pinned (`getValue()==[France]`, `valueAsString=="[France]"`); ink = raw-COS /Ink annotation (no `PDAnnotationInk` in the port) with /InkList page-user-space points round-tripping EXACTLY and hand-built /AP; free text = raw-COS /FreeText (+/DA) with round-trip; multi-page routing proven (multipage.pdf, pages 1+3); documents WITHOUT AcroForm export fine.
7. **Export matrix** (mode × type × re-read × fixture) in this report; authoritative T0a fixture set (`fixtures/out/`, sha256-pinned) adopted per the steer; RV-S P2-1 caveat honoured — form.pdf's state-less checkbox/radio serve the no-op/blank rows, not the appearance rows.
8. **Feed-forward delivered:** T9 build list (stub = skeleton; pre-fill widget audit; OW-2 store handle + OW-1 natural-size pin required; ink width polygon recommendation), T5 fill pitfalls (flag clear, state-less synthesis, list-read quirk, FQN keys, RuntimeException catch), T6 OW-17 mapping (/DA resource name → /DR COSName lookup → face; missing-name = silent appearance-less widget; generation lazy).
9. Artifacts: `StubDocStateExporter` + `ExportSpikeTest` (13 tests) + `T0aFixtures`/`SpikeForms` fixtures + shim `Path(Path)` copy-ctor; fixtures/out copied (sha256 verified); commit on `lane/t9r-spike` — no push; merge/reconcile after T3R lands per the wallclock ruling.
