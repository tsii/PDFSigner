package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.ui.document.surface.TileGrid
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * FR-15 T9 witness — the DSPRO native canary (comparison report §5, kept):
 * `fixtures/out/fw4.pdf` rendered at zoom 8 through the REAL platform
 * `android.graphics.pdf.PdfRenderer` must contain non-white pixels.
 *
 * Post-merge fix 3 (ruling exec-b2c3c456): the first cut constructed ONE MediaBox for
 * the FIVE-page fw4 renderer (the source constructor rejects that — geometry/pageCount
 * mismatch) and sampled a single cell. Corrected: per-page MediaBoxes come from the
 * production engine (PdfBox port, like RealTileSourceInstrumentedTest) and EVERY page
 * is sampled at MULTIPLE mid-page cells (fw4 carries dense "Step 1/Step 2" text blocks,
 * FR12_DIAG).
 *
 * Scope, honestly (the report documents the emulator/device divergence): this canary
 * fails if the tile pipeline ITSELF goes blank at density 8 (a regression), but it can
 * NOT reproduce the client's device failure — on gfxstream the native renderer does
 * not produce the blank-success tiles observed on the Pixel 10 Pro XL. The device
 * question stays with the FR15TileRender logcat (outcome=blank ⇒ H5 present).
 *
 * ART-only (PdfRenderer is native; Robolectric cannot run this class) — this is why it
 * lives in androidTest and NOT in the offline JVM gates; the JVM battery covers the
 * detection/fallback/heal/backpressure paths with fakes instead.
 */
@RunWith(AndroidJUnit4::class)
class Fr15NativeCanaryInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Before
    fun initEngine() {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    @Test
    fun `fw4 renders non-blank at zoom 8 on every page - multiple cells sampled`() {
        val file = File(context.cacheDir, "fw4.pdf")
        instrumentation.context.assets.open("fw4.pdf").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        // Per-page MediaBoxes from the production engine (T2R load API).
        val pdfBoxSource = PdfBoxDocumentSource { FileInputStream(file) }
        val document = pdfBoxSource.openDocument(CoreUri(Uri.fromFile(file).toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        assertEquals("fw4.pdf must expose its five pages", 5, document.pageCount)
        pdfBoxSource.close()

        val source = PdfRendererTileSource(
            PlatformRendererDocument(
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
            ),
            mediaBoxes,
        )
        try {
            // Mid-page cells per page (128-pt grid at density 8, fix 4): text band.
            val cells = listOf(1 to 1, 2 to 2, 3 to 3)
            for (page in 0 until mediaBoxes.size) {
                var dark = 0L
                var white = 0L
                for ((tileX, tileY) in cells) {
                    val request = TileRequest(page, tileX, tileY, 8f)
                    val tile = awaitTile(source, request)
                    assertNotNull("canary cell $request must deliver", tile)
                    val rect = TileGrid.userRect(request, mediaBoxes[page])
                    val (w, h) = TileGrid.tilePx(rect, 8f)
                    assertEquals("FR-15 fix 4 geometry: page $page cell ($tileX,$tileY)", w, tile!!.widthPx)
                    assertEquals(h, tile.heightPx)
                    dark += tile.argb.count {
                        (it shr 16 and 0xFF) < 128 && (it shr 8 and 0xFF) < 128 && (it and 0xFF) < 128
                    }
                    white += tile.argb.count { it == -0x1 }
                }
                assertTrue(
                    "page $page must render ink in its mid-page cells ($dark dark px)",
                    dark > 50,
                )
                assertTrue("page $page must render paper ($white white px)", white > 100)
            }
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
