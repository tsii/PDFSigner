package ink

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Benchmark harness for the JVM ink pipeline (T4a).
 *
 * Runs the full StrokeBuilder pipeline on synthetic touch streams
 * (fast / slow / mixed / jitter), each shaped like a real event batch
 * (100 samples @ 60 Hz), and prints per-stream timing plus a latency proxy
 * (us per 100-sample stroke burst) to stdout.
 *
 * Run:  ../gradlew :run     (from ink/)   or   gradle -p ink run
 */
object Benchmark {

    private const val SAMPLES = 100          // one burst of touch events
    private const val DT_NANOS = 16_000_000L // ~60 Hz
    private const val WARMUP_RUNS = 300
    private const val MEASURED_RUNS = 2_000

    /** Synthetic streams: returns a 100-sample touch stream at the given speed profile. */
    private enum class Stream { SLOW, FAST, MIXED, JITTER }

    private fun stream(kind: Stream): List<TouchSample> {
        val rnd = Random(42)
        val list = ArrayList<TouchSample>(SAMPLES)
        var x = 0f; var y = 0f
        for (i in 0 until SAMPLES) {
            val speed: Float = when (kind) {
                Stream.SLOW -> 25f
                Stream.FAST -> 1800f
                Stream.MIXED -> 400f + 700f * sin(2.0 * PI * i / 30).toFloat()
                Stream.JITTER -> 300f + rnd.nextFloat() * 900f
            }
            // move along a slightly curved path so geometry work is realistic
            val a = 0.15 * sin(2.0 * PI * i / 45)
            val d = speed * (DT_NANOS / 1_000_000_000.0)
            x += (d * cos(a)).toFloat()
            y += (d * sin(a)).toFloat()
            list.add(TouchSample(x, y, i * DT_NANOS))
        }
        return list
    }

    private fun timeRuns(samples: List<TouchSample>, p: InkParameters): Double {
        for (i in 0 until WARMUP_RUNS) StrokeBuilder.build(samples, p)
        // force a GC before timing so allocation noise does not favour one stream
        System.gc()
        var best = Double.MAX_VALUE
        var acc = 0.0
        for (i in 0 until MEASURED_RUNS) {
            val t0 = System.nanoTime()
            StrokeBuilder.build(samples, p)
            val dt = (System.nanoTime() - t0).toDouble()
            acc += dt
            if (dt < best) best = dt
        }
        // mean (and report best separately) in microseconds per 100-sample burst
        return acc / MEASURED_RUNS / 1_000.0
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val p = InkParameters(baseThickness = 8f)
        println("T4a ink pipeline benchmark (JVM, ${System.getProperty("java.version")}, 100 samples/burst, $WARMUP_RUNS warmup + $MEASURED_RUNS measured runs)")
        println()
        println("| stream | segments | vertices | us / 100-sample burst (mean) | us / segment |")
        println("|--------|----------|----------|------------------------------|---------------|")
        val results = LinkedHashMap<String, Pair<Double, Int>>()
        for (kind in Stream.entries) {
            val s = stream(kind)
            val usMean = timeRuns(s, p)
            val g = StrokeBuilder.build(s, p)
            val perSeg = usMean / (SAMPLES - 1)
            println("| ${kind.name.lowercase()} | ${SAMPLES - 1} | ${g.vertexCount} | %10.2f | %10.3f |"
                .format(usMean, perSeg))
            results[kind.name.lowercase()] = usMean to g.vertexCount
        }
        val worst = results.values.maxOf { it.first }
        println()
        println("Latency proxy (worst stream): %.2f us per 100-sample burst -> %.3f ms per stroke refresh at 60 Hz budget (16.7 ms).".format(worst, worst / 1000.0))
        println("That is %.2f%% of one 60 Hz frame.".format(worst / 1000.0 / 16.7 * 100.0))
    }
}
