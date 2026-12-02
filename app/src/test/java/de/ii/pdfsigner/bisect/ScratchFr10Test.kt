package de.ii.pdfsigner.bisect

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.app.PlacementFrameOverlay
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class ScratchFr10Test {

    companion object {
        private lateinit var formPdfPath: Path
        @BeforeClass @JvmStatic
        fun locateFixtures() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var found: File? = null
            while (dir != null) {
                val candidate = File(dir, "fixtures/out")
                if (File(candidate, "form.pdf").isFile) { found = candidate; break }
                dir = dir.parentFile
            }
            assertNotNull("fixtures/out not found", found)
            formPdfPath = File(found, "form.pdf").toPath()
        }
    }

    private val appContext get() = RuntimeEnvironment.getApplication()
    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
        override fun requestTile(r: de.ii.pdfsigner.core.TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) = onReady(null)
        override fun cancel(r: de.ii.pdfsigner.core.TileRequest) {}
    }

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(FileInputStream(File("/dev/null")).fd)

    private fun uri(): Uri = Uri.parse(formPdfPath.toUri().toString())
    private fun opener() = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    private fun freshSession(): RealDocumentSession {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(document, mediaBoxes, dummyPfd(), NoTiles(document.pageCount))
    }

    private fun freshPrepared(): OpenedDocument {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    private fun openDoc(): AppGraph {
        val session = freshSession()
        val graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(session.pageCount), session.mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(session, uri(), freshPrepared())
        idleMain()
        return graph
    }

    private val sigSmall = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(0f, 0f, 3f),
                    StrokePoint(40f, 6f, 4f),
                    StrokePoint(80f, -2f, 3f),
                ),
                colorArgb = 0xFF1D4ED8.toInt(),
                baseWidth = 3f,
            ),
        ),
    )

    private val sigBig = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(0f, 0f, 4f),
                    StrokePoint(60f, 0f, 4f),
                    StrokePoint(60f, 40f, 4f),
                ),
                colorArgb = 0xFF1D4ED8.toInt(),
                baseWidth = 4f,
            ),
        ),
    )

    private fun tapAt(graph: AppGraph, user: PdfPoint) {
        val (sx, sy) = graph.surface.surfaceTransform!!.userToScreen(0, user)
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, sx, sy, 0))
        idleMain()
    }

    private fun placeAndReactivate(graph: AppGraph, sig: SavedSignature, at: PdfPoint) {
        graph.setSavedSignatureForTesting(sig)
        graph.placeSavedSignature()
        tapAt(graph, at)
        assertNotNull("the tap must insert a placement", graph.activePlacement)
        graph.finalizePlacement()
        idleMain()
        assertEquals(AppMode.Browse, graph.mode)
        tapAt(graph, at)
        assertEquals(AppMode.SignPlace, graph.mode)
    }

    private fun composeFrameOverlay(graph: AppGraph): View {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
        view.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                    Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                        PlacementFrameOverlay(graph)
                    }
                }
            }
        }
        idleMain()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1080, 1920)
        idleMain()
        return view
    }

    private fun frameRectPx(graph: AppGraph): FloatArray {
        val transform = graph.surface.surfaceTransform!!
        val placement = graph.activePlacement!!
        val bounds = SignatureGeometry.placedBounds(placement.ink!!, placement)
        val tl = transform.userToScreen(placement.page, PdfPoint(bounds.left, bounds.top))
        val br = transform.userToScreen(placement.page, PdfPoint(bounds.right, bounds.bottom))
        return floatArrayOf(
            minOf(tl.first, br.first), minOf(tl.second, br.second),
            maxOf(tl.first, br.first), maxOf(tl.second, br.second),
        )
    }

    private fun dragOn(view: View, fromX: Float, fromY: Float, dx: Float, dy: Float) {
        val t0 = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, fromX, fromY, 0))
        val steps = 8
        for (i in 1..steps) {
            SystemClock.sleep(16)
            view.dispatchTouchEvent(
                MotionEvent.obtain(
                    t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE,
                    fromX + dx * i / steps, fromY + dy * i / steps, 0,
                ),
            )
        }
        SystemClock.sleep(16)
        view.dispatchTouchEvent(
            MotionEvent.obtain(t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, fromX + dx, fromY + dy, 0),
        )
        idleMain()
    }

    private fun probe(label: String, sig: SavedSignature, at: PdfPoint, corner: Int) {
        SaveShareTestSupport.initPortAssets()
        val graph = openDoc()
        placeAndReactivate(graph, sig, at)
        val view = composeFrameOverlay(graph)
        val f = frameRectPx(graph)
        val diagX = f[2] - f[0]
        val diagY = f[3] - f[1]
        val diag = kotlin.math.sqrt(diagX * diagX + diagY * diagY)
        val drag = 0.6f * diag
        val (sx, sy, dx, dy) = when (corner) {
            0 -> listOf(f[2], f[1], diagX / diag * drag, -diagY / diag * drag) // top-right
            else -> listOf(f[2], f[3], diagX / diag * drag, diagY / diag * drag) // bottom-right
        }
        dragOn(view, sx, sy, dx, dy)
        val after = graph.activePlacement!!
        println("SCRATCH $label: frame=${f.joinToString()}, drag=($dx,$dy), scale=${after.scale}, pos=${after.position}")
    }

    @Test
    fun probeA_big_300_400_bottomRight() = probe("A big sig (300,400) bottom-right", sigBig, PdfPoint(300f, 400f), 1)

    @Test
    fun probeB_big_300_400_topRight() = probe("B big sig (300,400) top-right", sigBig, PdfPoint(300f, 400f), 0)

    @Test
    fun probeC_small_150_650_topRight() = probe("C small sig (150,650) top-right", sigSmall, PdfPoint(150f, 650f), 0)

    @Test
    fun probeD_small_150_650_bottomRight() = probe("D small sig (150,650) bottom-right", sigSmall, PdfPoint(150f, 650f), 1)
// ---- probe with logging: is the DOWN reaching ANY hit area?
private fun probeLogged(label: String, sig: SavedSignature, at: PdfPoint, corner: Int) {
    SaveShareTestSupport.initPortAssets()
    val graph = openDoc()
    placeAndReactivate(graph, sig, at)
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val view = ComposeView(activity)
    activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
    val transform = graph.surface.surfaceTransform!!
    val placement = graph.activePlacement!!
    val bounds = SignatureGeometry.placedBounds(placement.ink!!, placement)
    val tl = transform.userToScreen(placement.page, PdfPoint(bounds.left, bounds.top))
    val br = transform.userToScreen(placement.page, PdfPoint(bounds.right, bounds.bottom))
    val leftPx = minOf(tl.first, br.first); val topPx = minOf(tl.second, br.second)
    val rightPx = maxOf(tl.first, br.first); val bottomPx = maxOf(tl.second, br.second)
    view.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                    Box(
                        Modifier.offset((leftPx / 3f).dp, (topPx / 3f).dp)
                            .size((rightPx - leftPx).dp / 3f, (bottomPx - topPx).dp / 3f)
                    ) {
                        de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame(
                            Modifier.fillMaxSize(),
                            onHandleDragStart = { c -> println("SCRATCH $label DRAG-START $c") },
                            onHandleDragBy = { c, o -> println("SCRATCH $label DRAG-BY $c $o") },
                            onHandleDragEnd = { println("SCRATCH $label DRAG-END") },
                        )
                    }
                }
            }
        }
    }
    idleMain()
    view.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, 1080, 1920)
    idleMain()
    val f = frameRectPx(graph)
    val diagX = f[2] - f[0]; val diagY = f[3] - f[1]
    val diag = kotlin.math.sqrt(diagX * diagX + diagY * diagY)
    val drag = 0.6f * diag
    val (sx, sy, dx, dy) = when (corner) {
        0 -> listOf(f[2], f[1], diagX / diag * drag, -diagY / diag * drag)
        else -> listOf(f[2], f[3], diagX / diag * drag, diagY / diag * drag)
    }
    dragOn(view, sx, sy, dx, dy)
    println("SCRATCH $label RESULT scale=${graph.activePlacement!!.scale}")
}

@Test
fun probeE_small_logged_topRight() = probeLogged("E small logged top-right", sigSmall, PdfPoint(150f, 650f), 0)

@Test
fun probeF_big_logged_topRight() = probeLogged("F big logged top-right", sigBig, PdfPoint(300f, 400f), 0)

@Test
fun probeG_big_150_650_topRight() = probeLogged("G big sig (150,650) top-right", sigBig, PdfPoint(150f, 650f), 0)

@Test
fun probeH_small_300_400_topRight() = probeLogged("H small sig (300,400) top-right", sigSmall, PdfPoint(300f, 400f), 0)

@Test
fun probeMap_small_hitBoxes() {
    SaveShareTestSupport.initPortAssets()
    val graph = openDoc()
    placeAndReactivate(graph, sigSmall, PdfPoint(150f, 650f))
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val view = ComposeView(activity)
    activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
    view.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                    PlacementFrameOverlay(graph)
                }
            }
        }
    }
    idleMain()
    view.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, 1080, 1920)
    idleMain()
    val f = frameRectPx(graph)
    println("SCRATCH MAP frame=" + f.joinToString())
    // sweep around the top-right corner (in 10px steps) and log which starts a gesture
    var y = f[1] - 40f
    while (y <= f[1] + 40f) {
        var x = f[2] - 50f
        while (x <= f[2] + 50f) {
            val t0 = SystemClock.uptimeMillis()
            view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, x, y, 0))
            for (i in 1..4) {
                SystemClock.sleep(16)
                view.dispatchTouchEvent(
                    MotionEvent.obtain(
                        t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE,
                        x + 30f * i / 4f, y + 30f * i / 4f, 0,
                    ),
                )
            }
            SystemClock.sleep(16)
            view.dispatchTouchEvent(
                MotionEvent.obtain(t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x + 30f, y + 30f, 0),
            )
            idleMain()
            val scaleNow = graph.activePlacement!!.scale
            if (scaleNow != 1f) println("SCRATCH MAP HIT at ($x,$y) scale=$scaleNow")
            x += 10f
        }
        y += 10f
    }
    println("SCRATCH MAP done scale=" + graph.activePlacement!!.scale)
}

@Test
fun probeVariants_small_topRight() {
    SaveShareTestSupport.initPortAssets()
    val graph = openDoc()
    placeAndReactivate(graph, sigSmall, PdfPoint(150f, 650f))
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    val view = ComposeView(activity)
    activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
    view.setContent {
        MaterialTheme {
            CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                    PlacementFrameOverlay(graph)
                }
            }
        }
    }
    idleMain()
    view.measure(
        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, 1080, 1920)
    idleMain()
    val f = frameRectPx(graph)
    listOf(
        "exactC" to listOf(f[2], f[1], 90.35f, -12.52f),
        "downRight" to listOf(f[2], f[1], 90.35f, 12.52f),
        "up47" to listOf(f[2], f[1], 90.35f, -47f),
        "rightOnly" to listOf(f[2], f[1], 90.35f, 0f),
        "upOnly" to listOf(f[2], f[1], 0f, -47f),
        "down" to listOf(f[2], f[1], 0f, 47f),
    ).forEach { (label, args) ->
        dragOn(view, args[0], args[1], args[2], args[3])
        println("SCRATCH VAR $label -> scale=${graph.activePlacement!!.scale} pos=${graph.activePlacement!!.position}")
    }
}

@Test
fun probeFresh_singlePoint() {
    // fresh graph per drag: (dx=+80,dy=-10) at TR-only point vs corner-overlap point
    listOf(
        "TR-only (right-20, top-20)" to listOf(20f, -20f),
        "exact corner" to listOf(0f, 0f),
        "BR-only (right-20, bottom-20)" to listOf(20f, 20f),
        "corner+10,+10" to listOf(10f, 10f),
    ).forEach { (label, off) ->
        SaveShareTestSupport.initPortAssets()
        val graph = openDoc()
        placeAndReactivate(graph, sigSmall, PdfPoint(150f, 650f))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
        view.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                    Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                        PlacementFrameOverlay(graph)
                    }
                }
            }
        }
        idleMain()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1080, 1920)
        idleMain()
        val f = frameRectPx(graph)
        dragOn(view, f[2] + off[0], f[1] + off[1], 80f, -10f)
        println("SCRATCH FRESH $label start=(${f[2] + off[0]},${f[1] + off[1]}) -> scale=${graph.activePlacement!!.scale}")
    }
}
}
