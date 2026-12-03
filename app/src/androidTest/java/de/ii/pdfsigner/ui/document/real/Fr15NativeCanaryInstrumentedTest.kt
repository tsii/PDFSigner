package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * FR-15 T9 witness — the DSPRO native canary (comparison report §5, kept):
 * `fixtures/out/fw4.pdf` page 1 rendered at zoom 8 through the REAL platform
 * `android.graphics.pdf.PdfRenderer` must contain non-white pixels.
 *
 * Scope, honestly (the report documents the emulator/device divergence): this canary
 * fails if the tile pipeline ITSELF goes blank at density 8 (a regression), but it
 * can NOT reproduce the client's device failure — on gfxstream the native renderer
 * does not produce the blank-success tiles observed on the Pixel 10 Pro XL. The
 * device question stays with the FR15TileRender logcat (outcome=blank ⇒ H5 present).
 *
 * ART-only (PdfRenderer is native; Robolectric cannot run this class) — this is why
 * it lives in androidTest and NOT in the offline JVM gates; the JVM battery covers
 * the detection/fallback/heal/backpressure paths with fakes instead.
 */
@RunWith(AndroidJUnit4::class)
class Fr15NativeCanaryInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    /** fw4.pdf page 1 MediaBox (FR12_DIAG): 611.98×791.97 pt. */
    private val mediaBox = PdfRect(left = 0f, bottom = 0f, top = 791.97f, right = 611.98f)

    @Test
    fun `fw4 page 1 renders non-blank at zoom 8 - native canary`() {
        val file = File(context.cacheDir, "fw4.pdf")
        instrumentation.context.assets.open("fw4.pdf").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        val source = PdfRendererTileSource(
            PlatformRendererDocument(
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
            ),
            listOf(mediaBox),
        )
        try {
            // A text-carrying cell: column 2, row 2 (mid-page, "Step 1/Step 2" band).
            val request = TileRequest(0, 2, 2, 8f)
            val tile = awaitTile(source, request)
            assertNotNull("canary tile must deliver", tile)
            val rect = TileGrid.userRect(request, mediaBox)
            val (w, h) = TileGrid.tilePx(rect, 8f)
            assertEquals("FR-15 fix 4 geometry: 128-pt cell at density 8", 1024, w)
            assertEquals(h, tile!!.heightPx)
            val dark = tile.argb.count {
                (it shr 16 and 0xFF) < 128 && (it shr 8 and 0xFF) < 128 && (it and 0xFF) < 128
            }
            val white = tile.argb.count { it == -0x1 }
            assertTrue(
                "the canary cell must carry ink ($dark dark of ${tile.argb.size} px)",
                dark > 50,
            )
            assertTrue("…and paper ($white white px)", white > 100)
        } finally {
            source.shutdown()
        }
    }

    private fun awaitTile(source: PdfRendererTileSource, request: TileRequest): RenderedTile? {
        val done = CountDownLatch(1)
        var tile: RenderedTile? = null
        source.requestTile(request) {
            tile = it
            done.countDown()
        }
        assertTrue("tile delivery must happen", done.await(15, TimeUnit.SECONDS))
        return tile
    }
}
