package de.ii.pdfsigner.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Exhaustive geometry witness for the rotated/cropped signature fix:
 * exact plan-table corners for 0/90/180/270, crop offsets, non-zero MediaBox origins,
 * normalized y-up visual boxes, UserUnit metadata, and round trips.
 */
class PageGeometryTest {

    private val media = PdfRect(left = 0f, bottom = 0f, top = 791.968f, right = 611.976f)
    private val crop = PdfRect(left = 36f, bottom = 48f, top = 719.968f, right = 575.976f)
    private val cropW = 539.976f
    private val cropH = 671.968f

    private fun geometry(rotation: Int, userUnit: Float = 1f) =
        PageGeometry(media, crop, rotation, userUnit)

    private fun assertPoint(expectedX: Float, expectedY: Float, actual: PdfPoint, eps: Float = 1e-3f) {
        assertTrue(abs(actual.x - expectedX) <= eps, "x: expected $expectedX, was ${actual.x}")
        assertTrue(abs(actual.y - expectedY) <= eps, "y: expected $expectedY, was ${actual.y}")
    }

    // ------------------------------------------------------------------ exact corner table

    @Test
    fun `rotation 0 maps crop top-left y-down to raw user space`() {
        val g = geometry(0)
        assertPoint(0f, 0f, g.userToVisual(PdfPoint(36f, 719.968f)))
        assertPoint(cropW, 0f, g.userToVisual(PdfPoint(575.976f, 719.968f)))
        assertPoint(0f, cropH, g.userToVisual(PdfPoint(36f, 48f)))
        assertPoint(cropW, cropH, g.userToVisual(PdfPoint(575.976f, 48f)))
        assertEquals(PdfRect(0f, 0f, cropH, cropW), g.visualBox)
    }

    @Test
    fun `rotation 90 maps clockwise-rotated crop corners to raw user space`() {
        val g = geometry(90)
        assertPoint(0f, 0f, g.userToVisual(PdfPoint(36f, 48f)))
        assertPoint(0f, cropW, g.userToVisual(PdfPoint(575.976f, 48f)))
        assertPoint(cropH, 0f, g.userToVisual(PdfPoint(36f, 719.968f)))
        assertPoint(cropH, cropW, g.userToVisual(PdfPoint(575.976f, 719.968f)))
        // width/height swap, y-up visual box
        assertEquals(cropH, g.visualWidth, 1e-4f)
        assertEquals(cropW, g.visualHeight, 1e-4f)
        assertEquals(PdfRect(0f, 0f, cropW, cropH), g.visualBox)
    }

    @Test
    fun `rotation 180 maps crop corners to raw user space`() {
        val g = geometry(180)
        assertPoint(0f, 0f, g.userToVisual(PdfPoint(575.976f, 48f)))
        assertPoint(cropW, 0f, g.userToVisual(PdfPoint(36f, 48f)))
        assertPoint(0f, cropH, g.userToVisual(PdfPoint(575.976f, 719.968f)))
        assertPoint(cropW, cropH, g.userToVisual(PdfPoint(36f, 719.968f)))
        assertEquals(PdfRect(0f, 0f, cropH, cropW), g.visualBox)
    }

    @Test
    fun `rotation 270 maps crop corners to raw user space`() {
        val g = geometry(270)
        assertPoint(0f, 0f, g.userToVisual(PdfPoint(575.976f, 719.968f)))
        assertPoint(0f, cropW, g.userToVisual(PdfPoint(36f, 719.968f)))
        assertPoint(cropH, 0f, g.userToVisual(PdfPoint(575.976f, 48f)))
        assertPoint(cropH, cropW, g.userToVisual(PdfPoint(36f, 48f)))
        assertEquals(PdfRect(0f, 0f, cropW, cropH), g.visualBox)
    }

    // ------------------------------------------------------------------ plan's 180 example

    @Test
    fun `plan 180 example visual 200 300 maps to raw 411_976 300`() {
        val g = PageGeometry(PdfRect(0f, 0f, 791.968f, 611.976f), rotation = 180)
        val raw = g.visualToUser(PdfPoint(200f, 300f))
        assertPoint(411.976f, 300f, raw)
        val back = g.userToVisual(raw)
        assertPoint(200f, 300f, back)
    }

    // ------------------------------------------------------------------ round trips

    @Test
    fun `all rotations round-trip raw and visual points including crop corners and centre`() {
        val points = listOf(
            PdfPoint(36f, 48f),
            PdfPoint(575.976f, 48f),
            PdfPoint(36f, 719.968f),
            PdfPoint(575.976f, 719.968f),
            PdfPoint(305.988f, 383.984f),
            PdfPoint(100f, 700f),
        )
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = geometry(rotation)
            for (p in points) {
                val visual = g.userToVisual(p)
                assertTrue(
                    visual.x >= -1e-3f && visual.x <= g.visualWidth + 1e-3f &&
                        visual.y >= -1e-3f && visual.y <= g.visualHeight + 1e-3f,
                    "rotation $rotation point $p -> visual $visual outside ${g.visualWidth}x${g.visualHeight}",
                )
                assertPoint(p.x, p.y, g.visualToUser(visual))
            }
            // visual -> raw -> visual, including visual box corners
            for (vp in listOf(
                PdfPoint(0f, 0f),
                PdfPoint(g.visualWidth, 0f),
                PdfPoint(0f, g.visualHeight),
                PdfPoint(g.visualWidth, g.visualHeight),
                PdfPoint(g.visualWidth / 2f, g.visualHeight / 2f),
            )) {
                assertPoint(vp.x, vp.y, g.userToVisual(g.visualToUser(vp)))
            }
        }
    }

    @Test
    fun `non-zero MediaBox origin and out-of-media crop intersection are handled`() {
        val mediaOffset = PdfRect(left = 36f, bottom = 24f, top = 815.968f, right = 647.976f)
        val cropOffset = PdfRect(left = 72f, bottom = 72f, top = 767.968f, right = 611.976f)
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(mediaOffset, cropOffset, rotation)
            val raw = PdfPoint(100f, 700f)
            assertPoint(raw.x, raw.y, g.visualToUser(g.userToVisual(raw)))
        }
        // Crop partly outside the MediaBox is intersected per PDF rules.
        val g = PageGeometry(
            mediaBox = PdfRect(0f, 0f, 100f, 100f),
            cropBox = PdfRect(-20f, -20f, 120f, 120f),
        )
        assertEquals(PdfRect(0f, 0f, 100f, 100f), g.cropBox)
        // Fully disjoint crop falls back to MediaBox.
        val fallback = PageGeometry(
            mediaBox = PdfRect(0f, 0f, 100f, 100f),
            cropBox = PdfRect(200f, 200f, 300f, 300f),
        )
        assertEquals(PdfRect(0f, 0f, 100f, 100f), fallback.cropBox)
    }

    @Test
    fun `media visual fallback frame maps crop visual points into media visual space`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = geometry(rotation)
            assertEquals(
                if (rotation == 90 || rotation == 270) media.height else media.width,
                g.mediaVisualWidth,
                1e-4f,
            )
            assertEquals(
                if (rotation == 90 || rotation == 270) media.width else media.height,
                g.mediaVisualHeight,
                1e-4f,
            )
            // Rotation is identical in both frames, so the crop->media visual map is a
            // translation: differences are constant for every crop visual point.
            val origin = g.visualToMediaVisual(PdfPoint(0f, 0f))
            for (p in listOf(
                PdfPoint(0f, 0f),
                PdfPoint(g.visualWidth, 0f),
                PdfPoint(0f, g.visualHeight),
                PdfPoint(g.visualWidth, g.visualHeight),
                PdfPoint(123f, 234f),
            )) {
                val mapped = g.visualToMediaVisual(p)
                assertEquals(origin.x + p.x, mapped.x, 1e-3f)
                assertEquals(origin.y + p.y, mapped.y, 1e-3f)
            }
            // And the mapped crop box stays inside the media visual box.
            assertTrue(origin.x >= 0f && origin.y >= 0f)
            assertTrue(origin.x + g.visualWidth <= g.mediaVisualWidth + 1e-3f)
            assertTrue(origin.y + g.visualHeight <= g.mediaVisualHeight + 1e-3f)
        }
        // Rotation 0: crop bottom-left (36,48) is the same point in media y-up space.
        val g0 = geometry(0)
        assertPoint(36f, 48f, g0.visualToMediaVisual(PdfPoint(0f, 0f)))
    }

    @Test
    fun `user unit is metadata and does not alter raw visual geometry (renderer fallback)`() {
        val g = geometry(90, userUnit = 1.5f)
        assertEquals(1.5f, g.userUnit)
        assertEquals(cropH, g.visualWidth, 1e-4f)
        assertEquals(cropW, g.visualHeight, 1e-4f)
        assertEquals(PdfRect(0f, 0f, cropW, cropH), g.visualBox)
        // The formulas stay raw, so tap conversion round-trips in raw units.
        val raw = PdfPoint(123f, 456f)
        assertPoint(raw.x, raw.y, g.visualToUser(g.userToVisual(raw)))
    }

    @Test
    fun `rotation normalization accepts full turns and falls back for non-quadrants`() {
        assertEquals(90, PageGeometry(media, crop, 450).rotation)
        assertEquals(270, PageGeometry(media, crop, -90).rotation)
        assertEquals(0, PageGeometry(media, crop, 45).rotation)
        assertEquals(1f, PageGeometry(media, crop, 0, userUnit = 0f).userUnit)
    }

    @Test
    fun `identity geometry keeps raw media box and zero origin`() {
        val g = PageGeometry.identity(PdfRect(36f, 24f, 865.89f, 631.276f))
        assertEquals(PdfRect(36f, 24f, 865.89f, 631.276f), g.mediaBox)
        assertEquals(PdfRect(36f, 24f, 865.89f, 631.276f), g.cropBox)
        assertEquals(0, g.rotation)
        assertEquals(PdfRect(0f, 0f, 841.89f, 595.276f), g.visualBox)
    }
}
