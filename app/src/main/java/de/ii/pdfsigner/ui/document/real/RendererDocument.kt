package de.ii.pdfsigner.ui.document.real

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer

/**
 * Minimal seam over the platform renderer (OW-21: `android.graphics.pdf.PdfRenderer` is
 * the ONLY sanctioned rendering path — the port's `PDFRenderer` is AWT-based and
 * forbidden). Keeping this surface tiny makes the tile math of
 * [PdfRendererTileSource] JVM/Robolectric-testable against a deterministic fake, while
 * the real implementation below runs on ART only (Robolectric has no PdfRenderer).
 *
 * Space convention (verified against the platform on the multipage fixture and the
 * fw4 rotated/cropped probe, emulator-5560): a renderer page's coordinate space has
 * its origin at the visible page's top-left, x to the right, y DOWN, in raw 1/72"
 * points. Its dimensions are CropBox-derived and `/Rotate`-applied, in RAW units
 * (`/UserUnit` is NOT applied — reports/signature_geometry_probe.json). It is exactly
 * the top-left/y-down counterpart of `PageGeometry.visualBox` (see
 * [PdfRendererTileSource.tileMatrixValues]).
 */
interface RendererPage : AutoCloseable {
    /** Page width in points (1/72") — top-left origin, y-down space. */
    val widthPt: Int

    /** Page height in points (1/72"). */
    val heightPt: Int

    /** Renders into [bitmap] (ARGB_8888) via the page→pixel [matrix]. */
    fun render(bitmap: Bitmap, matrix: android.graphics.Matrix)

    override fun close()
}

interface RendererDocument : AutoCloseable {
    val pageCount: Int

    fun openPage(pageIndex: Int): RendererPage

    override fun close()
}

/** The real backend: platform [PdfRenderer] on a seekable [ParcelFileDescriptor]. */
class PlatformRendererDocument(pfd: ParcelFileDescriptor) : RendererDocument {

    private val renderer = PdfRenderer(pfd)

    override val pageCount: Int get() = renderer.pageCount

    override fun openPage(pageIndex: Int): RendererPage = PlatformRendererPage(
        renderer.openPage(pageIndex),
    )

    override fun close() = renderer.close()

    private class PlatformRendererPage(private val page: PdfRenderer.Page) : RendererPage {
        override val widthPt: Int get() = page.width
        override val heightPt: Int get() = page.height
        override fun render(bitmap: Bitmap, matrix: android.graphics.Matrix) =
            page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

        override fun close() = page.close()
    }
}
