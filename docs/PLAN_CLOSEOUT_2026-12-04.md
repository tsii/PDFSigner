# Closeout Plan — PDF Signer FO-fold / formal verdict follow-up

**Attempt:** `exec-07a1717c` (R2 fallback, `cortecs/deepseek-v4-pro-0813`) · **UTC:** 2026-12-04T12:26:42Z
**Role:** COMPLEX TASK PLANNER (planning authority only — §4.1a; no code, no git, no gradle).
**Head:** main `ed882ce` (+ closeout state commits `9bcdf36`, `dd86da4`). FR-1..17 delivered;
FR-17 spot-E2E 5/5 PASS (`reports/E2E_FR17_CANDIDATE.md`); FR-15/16 T14R 11/11 GREEN
(`reports/T14R_FR1516.md`); MAIL_v8 preview (queue `836F083890B`) already sent, APK sha `8b3ff092…`.

---

## 0 · Scope triage result (what is real vs. stale)

Every scoped item was verified against current source + git history, not the row text alone.

| Scoped item | Triaged state | Evidence that decides | Category (§) |
|---|---|---|---|
| OW-89 (P1 theme-switch reset) | **CLOSED by code** — stale row | `MainActivity.kt:36-52` guard (`if (graph.openState == OpenState.Empty)`), `Ow89RecreationGuardWitnessTest.kt` (scenarios B/D), E2E step 3 ("session sha also unchanged across the dark-mode switch") | a |
| OW-90 (P3 uri-compare residual) | **still open, P3, post-delivery** | `handleIntent`/`onNewIntent`/onCreate guard show **no uri comparison** — finding unchanged | d |
| OW-91 (P3 polish observations) | **defer** (explicitly non-blocking in the row) | row text: "none blocks the release gate" | d |
| OW-92 (save entry unreachable) | **CLOSED by code** — stale row | `RExportWitnessTest.kt` OW-92 case (S07 Save → CreateDocument path, ~L211+) | a |
| OW-93 (filename edit ≠ export name) | **CLOSED by code** — stale row | `RExportWitnessTest.kt` OW-93 case (edited name reaches SAF + share) | a |
| OWED-DARK-PAGE (P1) | **real, open** | `DocumentSurface.kt:242` `pagePaint = … Color.WHITE` (hardcoded); no theme-token page background | c |
| OWED-F16-P2-1 (slack unit) | **real, trivial fix** | `SurfaceTransform.kt:169`/`:266` `TOP_EDGE_SLACK_PX = 0.501f` (px) consumed in doc-point space; `DocumentSurface.kt:548-552` OverScroller `roundToInt` | b |
| OWED-F16-P3-2 (readout flip) | **real, stance-only** | UI/UX board to record a stance; no code required unless stance says so | c |
| OWED-F16-P3-LASTPAGE | **real, design decision** | design seat decides whether to freeze an end-of-document variant | c |
| OWED-FR15-SEAM | **real, diagnostic** | P3 diagnostic owed to FR-15 owner (real-bitmap quiescence check) | b |
| OWED-ACC-B0-DARK | **closeable via board confirm** — E2E step 4 already measured arrows `#E6E0E9` + 0 black px + whole-screen dark frame | E2E step 4 (`s4_01_dark.png`); row says "not silently closed" → needs ACC-board sign-off | c→a |
| OWED-FR17-P2-2 (Robolectric frame delivery) | **real, test-infra fix** | `FR10HandleResizeWitnessTest.kt` not isolated; `app/build.gradle` only forks `Fr78910HarnessTest`+`Fr11JumpHarnessTest` (grep: no `forkEvery`, own `Recomposer`) | b |

No P0 findings remain. The only shipped-parity P1 is OWED-DARK-PAGE; by its own note it
"blocks nothing tonight" but must resolve before any dark-mode visual-conformance claim.

---

## 1 · Category (a) — bookkeeping-only closes (no code, no review seat)

These rows are satisfied by later commits; the orchestrator flips the rows to CLOSED with the
witness refs. All independent → run in parallel, ~zero wallclock.

### B1 — Close OW-89
- **task_id:** B1 · **source:** OW-89 (ACC3-R3 P1) · **difficulty:** trivial
- **evidence:** `MainActivity.kt:36-52`; `Ow89RecreationGuardWitnessTest.kt:227-303`; E2E step 3 "OW-89 guard held"
- **coder:** none · **review:** no · **depends_on:** — · **done_when:** OW-89 row → CLOSED (guard + witness + E2E ref)
- **witness/gate:** row text rewritten with the three refs above; no relitigation.

### B2 — Close OW-92
- **task_id:** B2 · **source:** OW-92 (R1_WIRE) · **difficulty:** trivial
- **evidence:** `RExportWitnessTest.kt` OW-92 case (S07 Save → `CreateDocument` SAF path restored)
- **coder:** none · **review:** no · **depends_on:** — · **done_when:** OW-92 → CLOSED
- **witness/gate:** row cites `RExportWitnessTest.kt` OW-92 test as the restore proof.

### B3 — Close OW-93
- **task_id:** B3 · **source:** OW-93 (R1_WIRE) · **difficulty:** trivial
- **evidence:** `RExportWitnessTest.kt` OW-93 case (edited name → SAF `EXTRA_TITLE` + share suggested name)
- **coder:** none · **review:** no · **depends_on:** — · **done_when:** OW-93 → CLOSED
- **witness/gate:** row cites `RExportWitnessTest.kt` OW-93 test.

---

## 2 · Category (b) — real code / test-infra / diagnostic fixes

Each independent; can ride one implementation wave. Non-visual implementation route
`my/work-amazon-fmr-ergo` (client directive 2026-12-04); a one-line readout unit fix may use the
**simple coder** seat `my/my-qwen38-flash-next` (see OPEN_QUESTIONS Q1).

### F1 — OWED-F16-P2-1: slack unit conversion (one-line unit fix)
- **task_id:** F1 · **source:** OWED-F16-P2-1 (ACC F1/F3 review) · **difficulty:** simple
- **evidence:** `SurfaceTransform.kt:169` (`TOP_EDGE_SLACK_PX / scale`) and `:266` (`0.501f`)
  consumed in doc-point space vs `DocumentSurface.kt:548-552` OverScroller `roundToInt` —
  landing error up to ~1.04 px vs 0.24 pt slack.
- **coder:** simple coder `my/my-qwen38-flash-next` (or `my/work-amazon-fmr-ergo` — see Q1)
- **review:** yes — simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`
- **depends_on:** — · **done_when:** unit test proves the landing error respects the 0.24 pt
  slack (no smooth-jump successor announce on a short/landscape page)
- **witness/gate:** fail-before (current ~1.04 px) → green-after unit test; readout-only, no behaviour change elsewhere.

### F2 — OWED-FR17-P2-2: isolate the FR-17 handle witness (test-infra)
- **task_id:** F2 · **source:** OWED-FR17-P2-2 (FR-17 review P2) · **difficulty:** simple/medium
- **evidence:** `FR10HandleResizeWitnessTest.kt` is now load-bearing for FR-17 handle evidence
  but runs in the shared JVM (`app/build.gradle` forks only `Fr78910HarnessTest`/`Fr11JumpHarnessTest`);
  shared-JVM Robolectric+Compose frame delivery reaches only the first composing class per run.
- **coder:** `my/work-amazon-fmr-ergo` (non-visual implementation)
- **review:** yes — simple review `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`
- **depends_on:** — · **done_when:** `FR10HandleResizeWitnessTest` runs order-independently
  (own `Recomposer` and/or `forkEvery`/fork isolation), proven both first-in-run and after the repro trio
- **witness/gate:** test green in isolation AND when ordered after `Fr3GraphSnapshotWitnessTest` "recapture…";
  gate `:app:testDebugUnitTest` + `:app:frHarnessTest` both EXIT=0.

### D1 — OWED-FR15-SEAM: tile-dst abutment diagnostic (no fix yet)
- **task_id:** D1 · **source:** OWED-FR15-SEAM (F1/F3 review) · **difficulty:** simple diagnostic
- **evidence:** faint lighter seams at tile-dst abutment (rows 531/1063/1594 at fit-width in tile-less
  frames) reclassified as production tile-dst abutment, not harness-only.
- **coder:** `my/work-amazon-fmr-ergo` (research/diagnostic; produces ≤25-line summary + artifacts)
- **review:** yes — simple review if it makes a classification claim; `my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`
- **depends_on:** — · **done_when:** real-bitmap quiescence check classifies the seam as
  production-visible (fix owed) or cosmetic/harness-only (book P3, defer)
- **witness/gate:** byte/pixel evidence at quiescence (tile-dst abutment rows), pinned artifacts sha;
  no speculative rewrite — classification first.

---

## 3 · Category (c) — design / acceptance decisions

Design content: `openrouter/meta/muse-spark-1.3` (Muse — design work only).
Acceptance/verdict: `my/China-GLM5.4` (author ≠ reviewer per board rules). No code unless a
decision says so. Operator-level calls route to the **Kimi K3.1 Pro deputy** (Automodus ON).

### C1 — OWED-DARK-PAGE: theme-token page background vs tinted-paper (the one P1)
- **task_id:** C1 · **source:** OWED-DARK-PAGE (deputy exec-8b475b48) · **difficulty:** complex decision
- **evidence:** `DocumentSurface.kt:242` `pagePaint` hardcoded `Color.WHITE` vs masters
  `S02_fullwidth_dark`/`S02_document_surface_dark` page window `#2B2930` + `#49454F` outline.
  Shipped-parity, NOT waived; must resolve before any dark-mode visual-conformance claim.
- **design seat:** Muse (propose theme-token page background vs tinted-paper)
- **board:** GLM 5.4 (accept/reject vs frozen masters, side-by-side whole-screen render)
- **depends_on:** — · **done_when:** board verdict recorded; if accepted, a fix task is spawned
  (visual implementation = `my/China-GLM5.4`)
- **witness/gate:** whole-screen side-by-side render (matching-state) beside the frozen dark master;
  "no new geometry/chrome mismatch" per the dark wording.

### C2 — OWED-F16-P3-2: manual-path readout flip (wide pages)
- **task_id:** C2 · **source:** OWED-F16-P3-2 · **difficulty:** stance-only
- **evidence:** companion-rule readout flip at top edge also occurs on the manual path for wide pages.
- **design seat:** none (record a stance) · **board:** GLM 5.4 records the stance
- **depends_on:** — · **done_when:** stance recorded in the ledger (accept-as-is → no code; else a follow-up)
- **witness/gate:** a written stance (no code needed to decide).

### C3 — OWED-F16-P3-LASTPAGE: last-page end-of-document variant
- **task_id:** C3 · **source:** OWED-F16-P3-LASTPAGE · **difficulty:** design decision
- **evidence:** last page bottom-aligns (34.2 dp of page N-1 undimmed above); master has no end-of-document variant.
- **design seat:** Muse (decide whether to freeze a variant) · **board:** GLM 5.4 accepts
- **depends_on:** — · **done_when:** freeze/don't-freeze recorded; a "don't" closes the row
- **witness/gate:** recorded decision; no blind master amendment.

### C4 — OWED-ACC-B0-DARK: board confirmation of the E2E step-4 evidence (→ closes to bookkeeping)
- **task_id:** C4 · **source:** OWED-ACC-B0-DARK (F6 review) · **difficulty:** analysis-only
- **evidence:** E2E step 4 `s4_01_dark.png`: whole-screen dark frame captured (top bar 29/27/32,
  dock ≈#1D1B20, bottom bar 55/52/62), arrow glyphs exactly `#E6E0E9`, **0** pure-black px,
  x-extents match the ledger; session sha unchanged across the dark switch (OW-89 held).
  Honest note 2: the ledger's y-row (742–754) is stale — glyphs sit at 718–729.
- **board:** GLM 5.4 confirms the whole-screen dark frame vs amended `S02_fullwidth_dark`
- **depends_on:** — · **done_when:** board confirms → row marked CLOSED (bookkeeping, category a)
- **witness/gate:** side-by-side of `s4_01_dark.png` vs the amended dark master; if the y-row delta is
  within tolerance, close; otherwise route any residual as a new finding (not re-open).

---

## 4 · Category (d) — deferred / stale / already delivered

### DEFER-1 — OW-90 (P3 uri-compare residual)
Post-delivery. `handleIntent`/`onNewIntent`/onCreate guard has **no uri comparison**; the
"back-without-process-death swallows a different-doc hand-over" nuance is unchanged. A targeted
probe (back → open different doc) decides whether a uri-refinement is owed. Not load-bearing for
the closeout verdict. Defer to post-delivery backlog (next :app touch).

### DEFER-2 — OW-91 (P3 polish observations)
IME covers Go; single-slot save-target inheritance; no in-app recapture. Row itself states
"none blocks the release gate". Post-delivery backlog; no action now.

### Already delivered (do not re-open)
OW-89, OW-92, OW-93 are satisfied by later commits (see §1) — treated as bookkeeping, not re-work.
The wide OW-1…OW-88 table contains many "next :touch" P3 polish rows intentionally deferred to
future seams; none was found genuinely unaddressed-in-current-code within this closeout scope.

---

## 5 · Mail — formal final-delivery verdict follow-up (no code)

### M1 — Send the formal verdict follow-up to `ts@ii.de`
- **task_id:** M1 · **source:** promised final-delivery verdict · **difficulty:** trivial (send step)
- **evidence:** MAIL_v8 preview already sent (queue `836F083890B`); APK sha `8b3ff092…`;
  E2E 5/5 PASS; T14R 11/11 GREEN. The verdict text is a composition + SMTP send — **no code, no build**.
- **coder:** none · **review:** no (comms; content already deputy-per preview wording)
- **depends_on:** B1–B3 (bookkeeping) + deputy ruling on disclosure wording (Q2 below)
- **done_when:** SMTP send recorded with queue ID + ledger booked
- **witness/gate:** queue ID + sender log; the verdict honestly discloses the shipped-parity
  dark-page P1 (C1) and the P3 seam diagnostic (D1) as known/owed rather than silently omitting them.

---

## 6 · Dependency-ordered sequence (minimal wallclock)

```
Wave 0 (parallel, ~0 wallclock):        B1 · B2 · B3        (bookkeeping closes)
Wave 1 (parallel, independent):         C1 (P1 design) · C2 · C3 · C4 (board) ·
                                        F1 · F2 · D1       (code/diagnostic)
Wave 2 (final):                         M1  (verdict send — gated on Wave 0 + deputy ruling Q2)
                                        DEFER-1 · DEFER-2  (post-delivery backlog; not in the critical path)
```

Nothing in Wave 1 blocks the verdict send: the P1 dark-page (C1) and P3 seam (D1) are disclosed,
not silently closed. M1 is the closeout terminal action.

---

## 7 · OPEN_QUESTIONS (never guessed)

- **Q1 (routing):** does a literal "one-line unit fix + witness" (F1) belong to the **simple coder**
  seat `my/my-qwen38-flash-next` (2026-12-03) or the **non-visual implementation** seat
  `my/work-amazon-fmr-ergo` (2026-12-04 "only")? The latter is the conservative read; the orchestrator
  or deputy adjudicates.
- **Q2 (mail scope):** should the verdict mail send now (disclosing C1/D1 as owed) or wait for a C1
  deputy ruling first? The row notes "blocks nothing tonight" for C1 and "non-blocking" for D1, so
  send-now-with-disclosure is the low-wallclock read — deputy confirms the exact wording.
- **Q3 (OW-90):** the E2E seat's parenthetical "ACTION_VIEW is guard-blocked for a different uri,
  OW-90" is not consistent with the current guard (which keys only on `openState == Empty`). A probe
  is required before OW-90 can be called closed or confirmed open — left as Q, not asserted.
- **Q4 (C4 y-row):** whether the stale ledger y-row (742–754 vs measured 718–729) is a report
  correction or a residual layering finding is a board call, not a planner call.