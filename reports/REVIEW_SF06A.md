# SF-06A Complex Review

**Attempt:** `REVIEW_SF06A 2026-12-05T12:42:12Z rev-a1`
**Route:** cortecs/deepseek-v4-pro-0813 (R2 fallback); author != reviewer; independent seat.
**Target:** branch `sf-06-log-redaction` in worktree `wt/close-sf06`; base `e641cda` (= `e641cda15f1708a77ca590ddf4efaeab35c1459c`).
**Commits:** `a1a1c8d` (AppLog wrapper), `60374c0` (buildConfig generation), `0f50dc4` (AppLogTest).
**Scope:** bounded SF-06A slice only — no call-site migration yet.
**Method:** static inspection of `AppLog.kt`, `AppLogTest.kt`, `app/build.gradle.kts`, and read-only
verification of existing gate logs/XML. Gradle not re-run.

## Verdict: PASS

No P0/P1/P2 findings. One P3 (informational) below.

## Verification

### Release is a true no-op for every public method
`AppLog.kt` wraps every call body in `if (BuildConfig.DEBUG)`. The overloads
`v/d/i/w/e` (both `message` and `tag, message` forms) all route to the gated primaries
(`AppLog.kt:24-50`). With `BuildConfig.DEBUG == false` in release, each returns without
constructing a `Log.*` bound value. No path emits outside the gate.

### Lazy detail not evaluated in release
`fun d(tag: String = DEFAULT_TAG, detail: () -> String)` invokes `detail()` only inside
`if (BuildConfig.DEBUG) Log.d(tag, detail())` (`AppLog.kt:55-58`). The lambda is never
called in release, so construction/formatting cost and any potential leak are both zero.
Witnessed by `AppLogTest.`lazy detail …`` asserting `evaluated == false` and empty logs
in the release branch.

### Debug keeps stable event/class evidence, never throwable messages
`withClass(event, throwable)` returns `"$event class=${throwable.javaClass.name}"`
(`AppLog.kt:60-61`). Only the *class name* is appended; `.message` is never touched.
Pinned by `AppLogTest.`warning … never the throwable message`` asserting the canary URI
is absent while `java.lang.RuntimeException` is present.

### API encourages fixed non-sensitive event codes
KDoc mandates fixed event codes / non-sensitive numeric-or-class data and forbids URI,
display name, field name, document text, parser message (`AppLog.kt:10-13`). `w/e` take
an `event` string; `v/d/i` take a `message` — no structured sensitive-uri overloads exist.

### BuildConfig.DEBUG gating correct for both variants
`app/build.gradle.kts` adds `buildConfig = true` under `buildFeatures` (`60374c0`,
`app/build.gradle.kts:49-52`) so `de.ii.pdfsigner.BuildConfig` is generated. `DEBUG` is
the stock AGP build-type flag (`true` for debug, `false` for release) — no custom field
overrides it. Release suppression therefore follows the standard build-type contract.

### No new permissions / dependencies / R8 changes
`git diff e641cda..0f50dc4 --name-only` yields exactly three files:
`app/build.gradle.kts` (+2 lines, `buildConfig = true` only), `AppLog.kt` (new),
`AppLogTest.kt` (new). No `AndroidManifest.xml`, no `proguard`, no dependency
addition/removal.

### Test quality
- **Canary:** `"content://private/Alice-contract.pdf"` is a realistic sensitive URI used
  to prove non-leakage (`AppLogTest.kt:20`).
- **Variant branches:** all three tests branch on `BuildConfig.DEBUG`, asserting both the
  debug emission and the release silence in one test each — covers both build types.
- **ShadowLog reset:** `@Before resetLog()` calls `ShadowLog.reset()` (`AppLogTest.kt:22-24`),
  so logs cannot bleed across tests.

## Gate evidence (read, not re-run)
- `wt/close-sf06/build/sf06a_debug_test.log` — focused AppLogTest, `BUILD SUCCESSFUL`.
- `wt/close-sf06/build/sf06a_release_test.log` — focused AppLogTest, `BUILD SUCCESSFUL`.
- `wt/close-sf06/build/sf06a_full_debug.log` — 335 tests, `BUILD SUCCESSFUL`.
- `wt/close-sf06/build/sf06a_full_release.log` — `335 tests completed, 1 failed`; sole
  failure `Fr78910HarnessTest > FR-10 … FAILED` at `Fr78910HarnessTest.kt:746`
  (`AssertionError`). Confirmed identical to the pre-existing baseline failure recorded
  independently on pristine `e641cda` in `REVIEW_SF02.md` (SF-02) and `REVIEW_SF07.md`
  (SF-07) — same test, same `:746` assertion. `Fr78910HarnessTest` is excluded only from
  **debug** (`app/build.gradle.kts:164-171`, pre-existing), so it surfaces solely in the
  release run. This failure is unrelated to SF-06A (AppLog) and predates the branch.

## P3 (informational)
- **API risk for B1/B2 call-site migration:** the debug-only lazy variant
  `d(tag, detail: () -> String)` and the plain `v/d/i(message)` passes the *raw* string
  through un-redacted in **debug** builds (`AppLog.kt:26-32,55-58`). Unlike `w/e`, which
  force class-name-only proof, these emit whatever the caller provides. The KDoc already
  forbids sensitive content here, but B1/B2 migration must ensure no document URI, field
  name or parser text is threaded through a `d/i/v` message or lazy `d {}` body — the
  silent-release invariant does not protect the debug log.