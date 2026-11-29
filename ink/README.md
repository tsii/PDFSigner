# ink — velocity-sensitive stroke math (T4a)

Plain Kotlin JVM module (no Android dependency) implementing the F3 freehand-pen
core math: touch samples → velocity filter → per-segment width → quadratic-Bézier
smoothing → variable-width stroke polygon, parameterized by base thickness and colour.

## Layout

```
src/main/kotlin/ink/Core.kt          TouchSample, InkParameters, StrokeGeometry
src/main/kotlin/ink/VelocityFilter.kt  EMA speed filter (px/s)
src/main/kotlin/ink/WidthProfile.kt    monotonic speed → width mapping (faster = thinner)
src/main/kotlin/ink/QuadSmoother.kt    midpoint quadratic-Bézier smoothing + segment sampler
src/main/kotlin/ink/StrokeBuilder.kt   full pipeline incl. sanitizing and polygon assembly
src/main/kotlin/ink/Benchmark.kt       synthetic-stream benchmark harness (stdout report)
src/test/kotlin/ink/InkPipelineTest.kt unit tests (monotonicity, invariants, degenerates)
```

## Pipeline

1. **Sanitize**: sort historical batches by timestamp, drop non-finite samples,
   drop duplicate timestamps.
2. **Velocity filter**: raw speed per sample = distance / Δt, fed through an EMA
   (α = `speedSmoothing`); duplicate Δt holds the previous value; touch-down speed is 0.
3. **Width mapping**: `w(v) = base·(minRatio + (maxRatio−minRatio)/(1 + v/halfWidthSpeed))`
   — strictly monotonically decreasing in v (F3: faster = thinner, slower = wider).
4. **Smoothing**: midpoint quadratic Bézier scheme — input points become control
   points, edge midpoints become on-curve anchors; stroke starts/ends exactly at
   touch-down/lift-off; sampled at ~`curveStepPx` spacing.
5. **Polygon**: left/right offsets at half the local width, joined with round
   (or butt) caps; stationary presses emit a round dot; empty input emits nothing.

## Commands (from this directory)

```bash
gradle test   # unit tests
gradle run    # benchmark: fast/slow/mixed/jitter streams, µs per 100-sample burst
```
