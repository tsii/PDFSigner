# T0b — DocState contract freeze (wallclock pass 2, item 1)

**Task:** T0b — DocState contract freeze · **Coder:** NV (`my/work-zai-org-glm-5.3-verda`) · **Review:** RV-C (`my/China-Deepseek-v4-pro`), booked immediately after this commit
**Project:** PDF Signer · **Branch:** `lane/t0b-contract` (no push) · **Scope:** freeze the cross-lane contract as JVM-only Kotlin in `core/`; gates T2–T11

## Ledger duties this contract freezes declarations for (quoted)

- **D-F1-import** — "Open PDFs via system picker and receive `application/pdf` share intents" → `DocumentSource(Uri)`, `Uri`, `OpenedDocument`
- **D-F1-multipage** — "Multi-page documents: fluid page turning, quick page jump" → `DocState.pageCount/currentPage`, `TileSource`/`RenderedTile`
- **D-F2-fields** — "All AcroForm types: text, checkbox, radio, dropdown; tap to fill/select" → `FieldValue` (keyed by qualified name)
- **D-F2-sigfield** — "Tapping a signature field opens the pen directly" → `SurfaceLayer.activatePen()`
- **D-F2-font** — "3-stage font resolution: field declaration → surrounding text runs → heuristic fallback" → `FontResolver`, `ResolutionStage`
- **D-F3-pen / D-F3-styles** — velocity-sensitive pen, colour/base thickness → `InkStroke`, `StrokePoint` (per-point width + base thickness + ARGB colour)
- **D-F3-store** — "Save one signature; insert later by tap; move/rescale before finalizing" → `SignaturePlacement` (position, scale, rotation)
- **D-F4-freetext** — "Free text anywhere on page; default size from surrounding text; user-adjustable" → `FreeTextItem`
- **D-F5-export-flat / D-F5-export-form** — flattened final vs. prefilled editable form → `Exporter`, `ExportMode`
- **D-F6-session** — "No state loss through navigation or app suspension" → `SESSION_SCHEMA_VERSION = 1`, `StoredSession`, `SessionState`, `SessionMigration`, `SessionStore`

## Step log

| Time (UTC) | Attempt | Step |
|---|---|---|
| 2026-11-29 21:32 | T0b-a1 | Intended step: read governing docs (PROJECT_DESCRIPTION, DUTY_LEDGER, WALLCLOCK, PLAN_CONSOLIDATED), then freeze the contract as JVM-only Kotlin in `core/`; goal `./gradlew :core:compileKotlin` green, commit on lane/t0b-contract. |
| 2026-11-29 21:35 | T0b-a1 | Read docs done. Worktree branches pre-T1 → no root Gradle build; decision: self-contained standalone Gradle harness **inside `core/`** to honor "touch only core/, reports/T0b.md" (root project hosts exactly one subproject `:core` → `./gradlew :core:compileKotlin` works verbatim). |
| 2026-11-29 21:46 | T0b-a1 | Wrapper: no wrapper jar anywhere in repo; `gradle wrapper` task timed out (daemon spin-up). Evidence-based fix: copied Flightmap's wrapper (Gradle 9.5.1, proven-green combo per T1 rationale, dist already in offline cache); Kotlin JVM plugin 2.3.21 also in dependency cache. No system-wide tool install needed (nothing to log in SESSION_LOG). |
| 2026-11-29 21:52 | T0b-a1 | Wrote contract sources (12 files, package `de.ii.pdfsigner.core` — matches T1 namespace `de.ii.pdfsigner`): DocState, Geometry (PdfPoint/PdfRect + user-space contract), FieldValue, InkStroke, FreeTextItem, SignaturePlacement, Session (version + migration hook + store), TileSource, SurfaceLayer, FontResolver, DocumentSource (incl. Uri), Exporter. KDoc on every declaration names its duty ID(s). No implementations. |
| 2026-11-29 21:57 | T0b-a1 | `./gradlew :core:compileKotlin` → **BUILD SUCCESSFUL in 4m 49s** (first run: daemon + plugin resolution). Added core/.gitignore (root .gitignore's `/build/` is root-anchored and does not reach core/core/build). |

## Summary (≤25 lines)

1. Cross-lane contract frozen as JVM-only Kotlin (Kotlin 2.3.21, toolchain 17, zero dependencies — N2/N7-friendly), package `de.ii.pdfsigner.core`.
2. **Binding coordinate contract:** all fill content in PDF user space (1/72", origin bottom-left, y-up, `PdfPoint`/`PdfRect`); screen conversion owned solely by the document surface's single transform matrix.
3. `DocState` = pageCount + currentPage + `fieldValues` (qualified name → `FieldValue`: Text/Checkbox/Radio/Dropdown) + `inkStrokes` + `freeTexts` + `signaturePlacements`.
4. Ink model carries per-point velocity-derived width + stroke base thickness + ARGB colour; session/export replay it without re-deriving (ink lane owns the math).
5. Session schema: explicit `SESSION_SCHEMA_VERSION = 1`, version-carrying `StoredSession`, `SessionMigration` (n→n+1 steps), `SessionStore.save/load/clear` — D-F6-session; core stays serialization-format-free (no JSON/XML dependency).
6. Interfaces frozen: `TileSource` (async, software-ARGB tiles, LRU-friendly), `SurfaceLayer.activatePen()` (D-F2-sigfield), `FontResolver` (3 stages, `ResolutionStage` evidence), `DocumentSource(Uri)` (SAF + share intent), `Exporter`/`ExportMode` (FLATTENED_FINAL / PREFILLED_EDITABLE_FORM).
7. Standalone harness note: this worktree has no root build (pre-T1 branch base), so `core/` hosts the Gradle root + module `core/core`; `./gradlew :core:compileKotlin` runs from `core/`. **Integration (merge):** hoist `core/core/{build.gradle.kts,src}` up one level, delete `core/{settings.gradle.kts,gradlew,gradlew.bat,gradle/,.gitignore}`, add `include(":core")` to the root settings — module script itself unchanged. Detail in `core/settings.gradle.kts`.
8. Evidence: `./gradlew :core:compileKotlin` BUILD SUCCESSFUL (Gradle 9.5.1, first run 4m49s incl. plugin resolution; offline dist cache hit, no network pulls beyond Maven metadata).
9. Status: contract committed on `lane/t0b-contract` ("T0b: contract freeze"), no push; RV-C review booked — done_when met pending review pass.
