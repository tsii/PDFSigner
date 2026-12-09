package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rotated/cropped page-geometry witnesses across the shared mapping seam:
 * PageLayout document space, SurfaceTransform round trips, TileGrid/FakeTileSource
 * visual boxes, signature auto-placement, and the legacy-180 display-shift contract.
 */
class RotatedPageGeometryWitnessTest {

    private val media = PdfRect(left = 0f, bottom = 0f, top = 791.968f, right = 611.976f)
    private val crop = PdfRect(left = 36f, bottom = 48f, top = 719.968f, right = 575.976f)

    private fun geometry(rotation: Int, withCrop: Boolean = true): PageGeometry =
        PageGeometry(media, if (withCrop) crop else media, rotation)

    private fun layout(rotation: Int, withCrop: Boolean = true): PageLayout {
        val g = geometry(rotation, withCrop)
        return PageLayout(listOf(g.mediaBox), pageGeometries = listOf(g))
    }

    private fun assertPoint(expected: PdfPoint, actual: PdfPoint, eps: Float = 0.01f) {
        assertTrue("x expected ${expected.x} was ${actual.x}", abs(actual.x - expected.x) <= eps)
        assertTrue("y expected ${expected.y} was ${actual.y}", abs(actual.y - expected.y) <= eps)
    }

    // ------------------------------------------------------------------ PageLayout

    @Test
    fun `layout keeps raw mediaBoxes and exposes visual doc rects`() {
        val g = geometry(90)
        val layout = layout(90)
        assertEquals(listOf(media), layout.mediaBoxes) // compatibility: RAW
        assertEquals(listOf(g.visualBox), layout.visualBoxes)
        assertEquals(g.visualWidth, layout.docWidth, 1e-4f)
        assertEquals(g.visualHeight, layout.pageHeights[0], 1e-4f)
        assertEquals(DocRect(0f, 0f, g.visualWidth, g.visualHeight), layout.docRect(0))
    }

    @Test
    fun `doc space is y-down visual space for every rotation`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = geometry(rotation)
            val layout = layout(rotation)
            val visual = PdfPoint(123f, 234f)
            val raw = g.visualToUser(visual)
            val (docX, docY) = layout.userToDoc(0, raw)
            assertEquals(visual.x, docX, 1e-3f)
            assertEquals(visual.y, docY, 1e-3f)
            assertPoint(raw, layout.docToUser(0, docX, docY))
        }
    }

    @Test
    fun `plan 180 visual point 200 300 is raw 411_976 300 and doc 200 300`() {
        val g = PageGeometry(media, rotation = 180)
        val layout = PageLayout(listOf(media), pageGeometries = listOf(g))
        assertPoint(PdfPoint(411.976f, 300f), layout.docToUser(0, 200f, 300f))
        val (docX, docY) = layout.userToDoc(0, PdfPoint(411.976f, 300f))
        assertEquals(200f, docX, 1e-3f)
        assertEquals(300f, docY, 1e-3f)
    }

    // ------------------------------------------------------------------ SurfaceTransform

    @Test
    fun `surface transform round-trips rotated cropped pages with non-zero media origin`() {
        val mediaOffset = PdfRect(left = 36f, bottom = 24f, top = 815.968f, right = 647.976f)
        val cropOffset = PdfRect(left = 72f, bottom = 72f, top = 767.968f, right = 611.976f)
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(mediaOffset, cropOffset, rotation)
            val layout = PageLayout(listOf(g.mediaBox), pageGeometries = listOf(g))
            val t = SurfaceTransform(layout).apply {
                setViewport(1200f, 1800f)
                reset()
            }
            for (raw in listOf(
                PdfPoint(100f, 700f),
                PdfPoint(600f, 100f),
                PdfPoint(305.988f, 383.984f),
            )) {
                val (sx, sy) = t.userToScreen(0, raw)
                val hit = t.screenToUser(sx, sy)
                assertNotNull("rotation $rotation raw $raw must hit the page", hit)
                assertEquals(0, hit!!.page)
                assertPoint(raw, hit.user)
            }
        }
    }

    // ------------------------------------------------------------------ TileGrid / FakeTileSource

    @Test
    fun `tile grid uses normalized y-up visual box for rotated pages`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = geometry(rotation)
            val vb = g.visualBox
            val first = TileGrid.userRect(TileRequest(0, 0, 0, 1f), vb)
            assertEquals(0f, first.left, 1e-4f)
            assertEquals(vb.top, first.top, 1e-4f)
            assertEquals(minOf(TileGrid.TILE_PT, vb.width), first.right, 1e-4f)
            assertEquals(maxOf(vb.top - TileGrid.TILE_PT, 0f), first.bottom, 1e-4f)
            val all = TileGrid.visibleTiles(0, vb, vb, 1f)
            val area = all.sumOf { (it.second.width * it.second.height).toDouble() }
            assertEquals(vb.width.toDouble() * vb.height, area, 0.01)
        }
    }

    @Test
    fun `fake tile source keeps identity geometry and cache keys`() {
        val fake = FakeTileSource()
        val raw = FakeDocumentPages.MEDIA_BOXES[0]
        assertEquals(raw, fake.mediaBox(0))
        assertEquals(PageGeometry.identity(raw).visualBox, fake.visualBox(0))
        // Same (page,tileX,tileY,zoom) key and same pixel dimensions as the raw box:
        // identity geometry has the same grid origin/size, so caches stay compatible.
        for (request in listOf(TileRequest(0, 0, 0, 1f), TileRequest(0, 2, 3, 1f))) {
            val fromFake = fake.render(request)
            val rawRect = TileGrid.userRect(request, raw)
            val (w, h) = TileGrid.tilePx(rawRect, request.zoom)
            assertEquals(w, fromFake.widthPx)
            assertEquals(h, fromFake.heightPx)
        }
    }

    @Test
    fun `fake tile source consumes rotated geometry with swapped visual box`() {
        val g = geometry(90)
        val fake = FakeTileSource(pageCount = 1, pageGeometries = listOf(g))
        assertEquals(g.visualBox, fake.visualBox(0))
        assertEquals(g.visualWidth, fake.visualBox(0).width, 1e-4f)
        val tile = fake.render(TileRequest(0, 0, 0, 1f))
        val rect = TileGrid.userRect(TileRequest(0, 0, 0, 1f), g.visualBox)
        val (w, h) = TileGrid.tilePx(rect, 1f)
        assertEquals(w, tile.widthPx)
        assertEquals(h, tile.heightPx)
    }

    // ------------------------------------------------------------------ signature placement

    @Test
    fun `auto placement anchor is visual bottom-third mapped back to raw`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = geometry(rotation)
            val anchor = SignatureGeometry.autoPlacementPoint(g)
            val visual = g.userToVisual(anchor)
            assertEquals(g.visualWidth / 2f, visual.x, 0.01f)
            assertEquals(g.visualHeight * 5f / 6f, visual.y, 0.01f)
        }
    }

    @Test
    fun `auto insert uses geometry and raw clamp stays on effective raw CropBox`() {
        val g = geometry(180)
        val sig = SavedSignature.capture(
            listOf(
                InkStroke(
                    page = 0,
                    points = listOf(StrokePoint(0f, 0f, 2f), StrokePoint(10f, 0f, 2f)),
                    colorArgb = 0xFF1A1A1A.toInt(),
                    baseWidth = 2f,
                ),
            ),
        )
        val controller = SignaturePlacementController(
            pageGeometry = { g },
            pageMediaBox = { g.mediaBox },
        ).apply { use(sig) }
        val placement = controller.insertAuto(0)!!
        assertPoint(SignatureGeometry.autoPlacementPoint(g), placement.position)
        // Raw clamp contract: the placement's raw ink bounds remain inside the effective
        // raw CropBox (not merely the MediaBox).
        val rawBounds = SignatureGeometry.placedBounds(sig.asPlacementInk(), placement)
        assertTrue(rawBounds.left >= g.cropBox.left - 0.01f)
        assertTrue(rawBounds.right <= g.cropBox.right + 0.01f)
        assertTrue(rawBounds.bottom >= g.cropBox.bottom - 0.01f)
        assertTrue(rawBounds.top <= g.cropBox.top + 0.01f)
        // A manual drag cannot park ink in the cropped-out MediaBox margin.
        val dragged = controller.moveBy(1000f, 0f)
        val draggedBounds = SignatureGeometry.placedBounds(sig.asPlacementInk(), dragged)
        assertEquals(g.cropBox.right, draggedBounds.right, 0.01f)
        assertTrue(draggedBounds.right <= g.mediaBox.right + 0.01f)
    }

    // ------------------------------------------------------------------ legacy sessions

    @Test
    fun `legacy 180 raw placement keeps its raw value but displays mirrored and needs re-placement`() {
        val g = PageGeometry(media, rotation = 180)
        val layout = PageLayout(listOf(media), pageGeometries = listOf(g))
        // Pre-fix auto-placement stored the RAW MediaBox anchor (bottom third in raw
        // y-up). It is NOT migrated: the stored value stays exactly this.
        val legacyRaw = SignatureGeometry.autoPlacementPoint(media)
        assertEquals(PdfPoint(media.width / 2f, media.height / 6f), legacyRaw)
        // Under the fixed visual mapping that same raw value appears in the TOP third
        // (visual y = H/6 instead of the intended 5H/6): the honest legacy shift.
        val visual = g.userToVisual(legacyRaw)
        assertEquals(media.width / 2f, visual.x, 0.01f)
        assertEquals(media.height / 6f, visual.y, 0.01f)
        val (docX, docY) = layout.userToDoc(0, legacyRaw)
        assertEquals(visual.x, docX, 0.01f)
        assertEquals(visual.y, docY, 0.01f)
        // Re-placement at the same visual intent yields a different raw value.
        val replacement = SignatureGeometry.autoPlacementPoint(g)
        assertEquals(media.width / 2f, replacement.x, 0.01f)
        assertEquals(media.height * 5f / 6f, replacement.y, 0.01f)
    }
}
