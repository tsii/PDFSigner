# Review — SF-06 release-witness test fix

- **Review seat:** simple review (`my/work-deepseek-ai-deepseek-v4.1-flash-1017-verda`), author != reviewer
- **Attempt ID:** SF06-RELWITNESS-REVIEW-1
- **UTC:** 2026-12-05T15:19:24Z (start) / 2026-12-05T15:2xZ (close)
- **Target:** branch `sf-06-release-witness-fix-2`, worktree `wt/close-sf06`, commit `edad072` on base `95b2770`
- **Scope reviewed:** `edad072` only — `Fr15SurfaceWitnessTest.kt`, `Fr15ProviderWitnessTest.kt`, `docs/SESSION_LOG.md`
- **Mode:** read-only; no Gradle executed (evidence reviewed from existing logs/XML)

## Verdict: PASS_WITH_CHANGES

P2/P3 findings only; no P0/P1. The commit satisfies the core requirement for the
behavioral tests (T3/T4/T6/T7, fix 5): debug log assertions are byte-identical to the
base, the behavioral assertions still run in release, and release silence is asserted.
The findings concern the five T8 log-contract tests, whose release branch short-circuits
before exercising anything.

## Findings

### P2-1 — Release branch of the 5 T8 log-contract tests is vacuous (early return before any behaviour)
`Fr15ProviderWitnessTest`: `T8 a render emits exactly one FR15TileRender line…`,
`T8 an LRU cache hit emits no render line`, `T8 the rotate-crop policy skip logs outcome dims`.
`Fr15SurfaceWitnessTest`: both T8 tests (`settled viewport…`, `a fully served settle…`).

In release each does:

```kotlin
if (!BuildConfig.DEBUG) {
    assertNoRenderLines()   // or assertNoAuditLines()
    return
}
```

`ShadowLog` was just reset in `@Before` and no render/layout call happened, so the
silence assertion is trivially true: it cannot fail even if a release-side regression
made the path log again, because the path never runs. The release variants of these five
tests are behaviourally no-ops (no `@Ignore`/`assumeTrue`, so literally not a "skip", but
they exercise nothing). This does not invalidate the overall invariant — the other
17 release tests run real behaviour and then assert silence — hence P2, not P1.

Suggested fix: in the release branch, run the same setup/trigger as debug (render the
tile, force the cache hit, perform the policy-skip layout) and then call the silence
helper, instead of returning immediately.

### P3-1 — Silence helpers are tag-local
`assertNoRenderLines()` checks only `FR15TileRender`, `assertNoAuditLines()` only
`FR15TileAudit`. Correct per layer (no cross-tag expectations), but a shared
"release log is empty" helper would harden the SF-06 invariant against future tag
additions. Optional.

### P3-2 — SESSION_LOG entry formatting
The two new `docs/SESSION_LOG.md` lines lack the leading `- ` bullet used by the
surrounding entries. Cosmetic only.

### P3-3 — Evidence timing note (verified, not a defect)
Release XML timestamps (15:15:17–15:15:56Z) and debug XML (15:16:34–15:16:55Z) precede
the commit time (15:17:09Z). File mtimes are 15:09:23/15:09:35 and the worktree is clean,
so the tested tree matches `edad072`; the run-then-commit order is expected and the
evidence is usable.

## Verification performed

| Check | Result |
|---|---|
| `BuildConfig.DEBUG` used as the branch (not a custom flag / assume) | PASS — `de.ii.pdfsigner.BuildConfig`, generated per variant; `AppLog` itself is gated on the same flag |
| Debug log assertions unchanged vs base | PASS — every removed assertion line in the diff is present verbatim in the new file inside the `BuildConfig.DEBUG` branch; only lines removed are the unguarded ones that were re-added guarded |
| Debug behavioural coverage unchanged | PASS — no debug-path statement deleted except the log checks; `assertEquals(2, renderLines().size)` etc. retained |
| No weakened assertions | PASS — no matchers relaxed; release branches add an assertion, never remove one |
| Behavioural assertions run in release | PASS for T3/T4 (provider), T6/T7 + fix 5 (surface) — they execute the scenario and only the log-content check is swapped for a silence check |
| No whole-test skips | PASS literally (no `@Ignore`, no `assume*`); see P2-1 for the T8 release no-op |
| Test names / structure intact | PASS — 9 provider + 13 surface `@Test` before and after; all `fun \`…\`` names identical |
| Helpers clean | PASS — two small private helpers with KDoc, consistent with existing style |
| Production code untouched | PASS — diff is 2 test files + `docs/SESSION_LOG.md` |
| Release gate evidence | PASS — `build/test-results/testReleaseUnitTest`: provider 9/0F, surface 13/0F, AppLogTest 4/0F = 26/26, `skipped="0"`, `errors="0"`; `build/sf06_relwitness_release.log` `BUILD SUCCESSFUL` |
| Debug gate evidence | PASS — `build/test-results/testDebugUnitTest`: provider 9/0F, surface 13/0F = 22/22, `skipped="0"`; `build/sf06_relwitness_debug.log` `BUILD SUCCESSFUL` |

## Recommendation
Mergeable as-is for the green gates; the P2-1 change is a small follow-up (keep the
trigger in the release branch of the five T8 tests) and does not require a new build
gate beyond the existing focused FR15 runs.
