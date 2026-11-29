# PDF Signer — Consolidated Plan (planner output, chain decisions)

> Source: complex task-planning seat `my/China-Deepseek-v4-pro` (sa-9810c9f4), 2026-11-30.
> Planning authority only (§4.1a). Routes legend: NV=`my/work-zai-org-glm-5.3-verda` ·
> VI=`my/China-GLM5.4` · DG=`openrouter/meta/muse-spark-1.3` · ACC=`my/China-GLM5.4` fresh
> instance (author≠reviewer) · RV-C=`my/China-Deepseek-v4-pro` ·
> RV-S=`my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda` · `none`=orchestrator.

| task_id | title | diff | coder | review | depends_on | done_when |
|---|---|---|---|---|---|---|
| T1 | Scaffold: Gradle, Compose Activity + AndroidView host, minSdk=stable, i18n res, no-permission manifest | simple | VI | no | — | `./gradlew assembleDebug` green; merged manifest has no INTERNET (D-N7 seed); host renders empty View |
| T2 | PDFBox on Android + document load: SAF picker + `application/pdf` share intent → PDDocument | complex | NV | yes · RV-C | T1 | D-F1-import: emulator UI test opens doc from picker AND share-in; page count read |
| T3 | Tiled document surface: pan/zoom/fling, multi-page, LRU tile cache, one transform matrix | complex | NV | yes · RV-C | T2 | D-F1-multipage: emulator on ≥5-page fixture scrolls/jumps fluidly |
| T4 | **Ink de-risk prototype**: velocity-sensitive stroke (historical samples→quad Bézier→synchronous draw) + latency benchmark + pen colour/thickness | complex | NV | yes · RV-C | T1 | D-F3-pen + D-F3-styles + D-N1-latency: benchmark numbers recorded, emulator draw test green |
| T5 | AcroForm engine: text/checkbox/radio/dropdown; tap-to-fill; sig-field opens pen | complex | NV | yes · RV-C | T2, T4 | D-F2-fields + D-F2-sigfield: emulator fills each field type; sig tap activates pen |
| T6 | 3-stage font resolution: declared → surrounding text runs → heuristic fallback | complex | NV | yes · RV-C | T2 | D-F2-font: unit tests on fixture PDFs (declared/undeclared/curved) pass |
| T7 | Free text on page (place/type, default size from T6, per-item resize) | simple | NV | yes · RV-S | T3, T6 | D-F4-freetext: emulator places+types, default vs adjusted size |
| T8 | Signature store: save one, tap-insert, drag/pinch move/rescale | simple | NV | yes · RV-S | T3, T4 | D-F3-store: save → new doc → insert → drag/pinch emulator test |
| T9 | Export both modes: flattened final + prefilled editable form (ink/freetext as annotations) | complex | NV | yes · RV-C | T5, T7, T8 | D-F5-export-flat + D-F5-export-form: automated check — flat has no editable fields; form fields open in a PDF reader |
| T10 | Save to storage + system share sheet | simple | NV | yes · RV-S | T9 | D-F5-share: emulator save + share out |
| T11 | Session lifecycle: save/load WIP, survive suspend/resume | simple | NV | yes · RV-S | T1, T5 | D-F6-session: suspend/resume preserves all inputs |
| T12 | UI design: screen masters for chrome, pen toolbar, sheets/dialogs | complex | DG | yes · ACC | T1 | Masters delivered + design comparison brief (whole-screen side-by-side) |
| T13 | M3 chrome impl per masters: top/bottom bars, theming (dark/light), wire pen controls + export/share buttons | complex | VI | yes · ACC | T12, T4, T10 | Matching-state render beside master approved by ACC (author≠reviewer) |
| T14 | Emulator test suite per duty, run against merged tree | simple | none | no | T3,T5,T7,T8,T9,T10,T11,T13 | Every duty D-F1…D-N7 witnessed by emulator-validated run; all gates green |
| T15 | Build delivery candidate APK, sha256-pin, hand off | trivial | none | no | T14 | APK built + pinned; candidate ready (SMTP step = D-DELIVERY) |

## Lane grouping (merge order)

- **Lane A · core-pdf**: T2 → {T3, T6}
- **Lane B · ink** (de-risk, earliest): T4 — starts right after T1
- **Lane C · forms**: {T5, T7, T8} — merge onto A+B
- **Lane D · export**: T9 → T10
- **Lane E · UI**: T12 → T13 (design → implement → accept)
- **Lane F · integration**: T11, T14 → T15

**Merge sequence:** T1 → [A ∥ B] → C → D → [E overlay + session] → F → T15.

## Parallelism (round-scoped recommendation)

- **T4 (ink) is the first de-risking milestone** — run it immediately after T1, parallel to Lane A.
- T3 ∥ T6 (both need T2); T12 (design) runs anytime after T1, parallel to all coding.
- After deps clear, {T5, T7, T8} fan out in parallel; then T9 → T10 sequential.
- Respect caps: ≤4 concurrent writers, ≤6 GLM coders; stagger starts, backpressure on the
  single Gradle-heavy run per worktree.

## OPEN_QUESTIONS

- Whether plain Apache PDFBox compiles cleanly on Android (font subsetting/Type0 CJK) or needs
  a maintained Android port — resolve in T2 with evidence before T6/T9 build on it.
- **(from T1, non-blocking)** AGP 8.13.2 warns "tested up to compileSdk 36" and D8 "API level 37
  not supported" although the build is green and reproducible — an AGP-9.1+ upgrade is a
  build-wide decision (would also unlock Compose 1.12.x); defer until a lane actually hits an
  AGP limit, then a planner consult decides.
