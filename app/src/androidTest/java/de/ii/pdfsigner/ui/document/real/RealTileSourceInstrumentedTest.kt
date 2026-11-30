package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.ui.document.surface.TileGrid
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
 * T3 ART witness — the REAL platform `android.graphics.pdf.PdfRenderer` (OW-21) against
 * the REAL multipage.pdf fixture (6 pages, distinct page numbers, A4 MediaBoxes): page
 * geometry through the production engine (PdfBox port + `PDFBoxResourceLoader.init`),
 * tile pixel dims on the zoom ladder, and genuine rendered content (white paper + dark
 * text — a placeholder tile would be a uniform grey). Robolectric cannot run this class:
 * PdfRenderer is native-only.
 */
@RunWith(AndroidJUnit4::class)
class RealTileSourceInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun initEngine() {
        // Production startup requirement (T3 item 3): once, with the real AssetManager.
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    /** Opens the real fixture: PdfBox for geometry, platform PdfRenderer for pixels. */
    private fun <R> withSession(block: (RealDocumentSession) -> R): R {
        val file = File(context.cacheDir, "multipage.pdf")
        InstrumentationRegistry.getInstrumentation().context.assets.open("multipage.pdf").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        val source = PdfBoxDocumentSource { FileInputStream(file) }
        val document = source.openDocument(CoreUri(Uri.fromFile(file).toString()))
        val session = RealDocumentSession(
            document = document,
            mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) },
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY),
        )
        try {
            return block(session)
        } finally {
            session.close()
        }
    }

    private fun awaitTile(session: RealDocumentSession, request: TileRequest): RenderedTile? {
        val done = CountDownLatch(1)
        var tile: RenderedTile? = null
        session.tileSource.requestTile(request) {
            tile = it
            done.countDown()
        }
        assertTrue("tile delivery must happen", done.await(15, TimeUnit.SECONDS))
        return tile
    }

    @Test
    fun `real multipage pdf yields 6 a4 pages and the renderer space matches the mediabox`() {
        withSession { session ->
            assertEquals(6, session.pageCount)
            val mb = session.mediaBoxes[0]
            assertEquals(0f, mb.left, 0.01f)
            assertEquals(595.27563f, mb.width, 0.5f)
            assertEquals(841.8898f, mb.height, 0.5f)
        }
        // Render-space policy precondition (T3): platform page dims == MediaBox dims.
        // (CacheDir fixture file persists from withSession above.)
        val file = File(context.cacheDir, "multipage.pdf")
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PlatformRendererDocument(pfd).use { renderer ->
                assertEquals(6, renderer.pageCount)
                renderer.openPage(0).use { page ->
                    assertEquals(595, page.widthPt)
                    assertEquals(841, page.heightPt)
                }
            }
        }
    }

    @Test
    fun `tiles on the zoom ladder have exact pixel dims and real content`() {
        withSession { session ->
            val mb = session.mediaBoxes[0]
            for (zoom in TileGrid.ZOOM_LADDER) {
                val request = TileRequest(0, 0, 0, zoom)
                val tile = awaitTile(session, request)
                assertNotNull("tile at zoom $zoom", tile)
                val rect = TileGrid.userRect(request, mb)
                val (w, h) = TileGrid.tilePx(rect, zoom)
                assertEquals("width at zoom $zoom", w, tile!!.widthPx)
                assertEquals("height at zoom $zoom", h, tile.heightPx)

                val distinct = tile.argb.distinct()
                assertTrue(
                    "zoom $zoom tile must have real content (${distinct.size} distinct colours)",
                    distinct.size > 20,
                )
                // The fixture's header band + heading text sit in the top 60pt → tile
                // (0,0,0) must contain near-black text pixels and white paper — rendered
                // content, not a uniform placeholder.
                val dark = tile.argb.count {
                    (it shr 16 and 0xFF) < 100 && (it shr 8 and 0xFF) < 100 && (it and 0xFF) < 100
                }
                val white = tile.argb.count {
                    (it shr 16 and 0xFF) > 200 && (it shr 8 and 0xFF) > 200 && (it and 0xFF) > 200
                }
                assertTrue("zoom $zoom must render text pixels ($dark dark)", dark > 50)
                assertTrue("zoom $zoom must render paper pixels ($white white)", white > 100)
            }
        }
    }

    @Test
    fun `different pages render different content`() {
        withSession { session ->
            val page0 = awaitTile(session, TileRequest(0, 0, 0, 2f))!!
            val page5 = awaitTile(session, TileRequest(5, 0, 0, 2f))!!
            // Same grid cell, same geometry: only the page's content differs ("Page 1"
            // vs "Page 6" headings, per-page body line counts).
            var differing = 0
            for (i in page0.argb.indices) {
                if (page0.argb[i] != page5.argb[i]) differing++
            }
            assertTrue("pages 0 and 5 must render distinguishable tiles ($differing px)", differing > 100)
        }
    }
}
