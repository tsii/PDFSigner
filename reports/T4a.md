## Step log
- [2026-11-29T21:32:37Z] T4a-a1 START: read §F3 + duty ledger, then implement JVM stroke math in ink/ (velocity filter, width mapping, Bézier smoothing, variable-width polygon + tests + benchmark).
- [2026-11-29T21:44Z] T4a-a2 IMPLEMENT: ink/ Gradle module written (Core, VelocityFilter, WidthProfile, QuadSmoother, StrokeBuilder, Benchmark) + 23 unit tests. Compile fix: missing `import org.junit.Test`; 4 test-design bugs fixed (metric used bbox extent incl. touch-down cap; constant-speed test did not move the point; midpoint-scheme anchors; cap radius in bounds assertions). Benchmark stdout ASCII-safe ("us") because this container's JVM/locale chain mangles "µ" on JDK 17 piped stdout (evidence: javap shows correct constants; direct java with -Dsun.stdout.encoding=UTF-8 prints µs).
- [2026-11-29T22:10:46Z] T4a-a3 VERIFY: clean `gradle clean test run` — 23/23 tests PASSED, benchmark table below (single clean run, OpenJDK 17.0.20.1, Gradle 8.10.2, Kotlin 2.0.21). DONE.

## Summary (≤25 lines)
- Scope: plain JVM Kotlin module `ink/` — touch samples (x,y,t; historical batches, unsorted, duplicate timestamps, non-finite values tolerated) → EMA velocity filter → monotonic speed→width mapping (faster=thinner, slower=wider; clamped band, parameterized by base thickness) → midpoint quadratic-Bézier smoothing (starts/ends exactly at touch-down/lift-off, passes through edge midpoints, C1) → variable-width closed polygon with round caps, parameterized by base thickness + colour; stationary press → round dot.
- Tests: 23/23 green — width monotonicity & band clamps, EMA convergence/variance/duplicate-timestamp, smoothing invariants (endpoints, midpoints, collinearity, length, degenerate sizes), whole-pipeline degenerates (empty, single, stationary, zero-Δt, unsorted batch equivalence, non-finite skip, bounds containment, colour/thickness carry-through, slow-vs-fast width).
- Benchmark (100-sample bursts @ ~60 Hz, 300 warmup + 2000 measured): worst stream ~23 µs per burst ≈ 0.14% of one 60 Hz frame — per-segment cost ≤ 0.233 µs. Verdict: ample headroom for D-N1-latency (JVM side; Android render path measured separately at T4b/emulator).
- Files: ink/{settings,build}.gradle.kts, gradle.properties, README.md, src/{main,test}/kotlin/ink/*. No Android dependencies (kotlin-stdlib + JUnit4 only).

## Benchmark results (clean run, 2026-11-29T22:10Z, OpenJDK 17.0.20.1)
| stream | segments | vertices | µs / 100-sample burst (mean) | µs / segment |
|--------|----------|----------|------------------------------|---------------|
| slow   | 99       | 414      | 18.43                        | 0.186         |
| fast   | 99       | 1206     | 23.07                        | 0.233         |
| mixed  | 99       | 548      | 8.97                         | 0.091         |
| jitter | 99       | 612      | 9.74                         | 0.098         |

Latency proxy (worst stream): 23.07 µs per 100-sample burst → 0.023 ms per stroke refresh; 0.14% of a 16.7 ms / 60 Hz frame budget.
