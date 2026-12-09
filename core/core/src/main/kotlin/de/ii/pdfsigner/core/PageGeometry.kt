package de.ii.pdfsigner.core

import kotlin.math.max
import kotlin.math.min

/**
 * The one immutable page-geometry value shared by extraction, layout, tiles and
 * placement (fix for rotated/cropped-page signature geometry).
 *
 * A PDF page has two different coordinate spaces:
 *
 * - **Raw PDF user space** — the space every persisted/exported coordinate uses
 *   ([PdfPoint] contract): [mediaBox], y-up. `/CropBox` and `/Rotate` do not change it.
 * - **Visual space** — what a viewer displays and what `android.graphics.pdf.PdfRenderer`
 *   renders: the visible crop, rotated clockwise by `/Rotate`, measured from the visible
 *   page **top-left, y-down** (the plan's `(X,Y)` convention).
 *
 * [userToVisual]/[visualToUser] are the exact inverse pair from the reviewed plan
 * (0/90/180/270). Both use the raw-unit visual convention, i.e. one unit is one raw PDF
 * user-space unit; `/UserUnit` is exposed as metadata but deliberately NOT applied to the
 * visual geometry (safe fallback — see below). [visualBox] is the same visual space
 * re-expressed as a normalized **y-up** box for tile/renderer math:
 * `left=0, bottom=0, right=visualWidth, top=visualHeight`.
 *
 * `PageLayout` owns the y-down document space and calls these methods directly; the
 * exporters keep consuming raw user-space coordinates unchanged.
 *
 * **UserUnit fallback (emulator-5560 probe, reports/signature_geometry_probe.json):**
 * Android 17 `PdfRenderer` reports CropBox-derived, rotated page dimensions in RAW units
 * and ignores `/UserUnit` (a `/UserUnit 1.5` page still reports 611x791 for a
 * 611.976x791.968 MediaBox). Applying UserUnit to the app's visual space would therefore
 * desynchronise layout/tiles from the platform renderer, so the visual geometry uses the
 * raw crop dimensions; [userUnit] remains available for metadata/future support and the
 * raw export coordinates are unaffected.
 */
class PageGeometry(
    /** Raw inherited MediaBox (PDF user space, y-up). */
    val mediaBox: PdfRect,
    cropBox: PdfRect = mediaBox,
    rotation: Int = 0,
    userUnit: Float = 1f,
) {
    /** Effective inherited CropBox, intersected with [mediaBox] per PDF rules. */
    val cropBox: PdfRect = effectiveCrop(cropBox, mediaBox)

    /** Normalized clockwise page rotation: 0, 90, 180 or 270. */
    val rotation: Int = normalizeRotation(rotation)

    /** Raw `/UserUnit` (default 1). Metadata only in the current renderer fallback. */
    val userUnit: Float = if (userUnit.isFinite() && userUnit > 0f) userUnit else 1f

    init {
        require(mediaBox.width > 0f && mediaBox.height > 0f) { "degenerate MediaBox $mediaBox" }
        require(this.cropBox.width > 0f && this.cropBox.height > 0f) {
            "degenerate CropBox ${this.cropBox}"
        }
        require(this.userUnit.isFinite() && this.userUnit > 0f) {
            "UserUnit must be > 0, was ${this.userUnit}"
        }
    }

    /** Crop width after rotation, in raw user-space units (renderer space). */
    val visualWidth: Float =
        if (rotation == 90 || rotation == 270) cropBox.height else cropBox.width

    /** Crop height after rotation, in raw user-space units (renderer space). */
    val visualHeight: Float =
        if (rotation == 90 || rotation == 270) cropBox.width else cropBox.height

    /**
     * Normalized **y-up** visual box for TileGrid/renderer math: origin at the visible
     * page's bottom-left, width/height swapped for 90/270. This is NOT the top-left
     * y-down convention of [userToVisual]; it is the renderer's y-up counterpart.
     */
    val visualBox: PdfRect = PdfRect(
        left = 0f,
        bottom = 0f,
        top = visualHeight,
        right = visualWidth,
    )

    /** MediaBox width after rotation, in raw user-space units (renderer fallback space). */
    val mediaVisualWidth: Float =
        if (rotation == 90 || rotation == 270) mediaBox.height else mediaBox.width

    /** MediaBox height after rotation, in raw user-space units (renderer fallback space). */
    val mediaVisualHeight: Float =
        if (rotation == 90 || rotation == 270) mediaBox.width else mediaBox.height

    /**
     * Normalized y-up MediaBox visual box (rotation applied), used by the renderer's
     * MediaBox-space fallback on platforms that ignore CropBox for page dimensions.
     */
    val mediaVisualBox: PdfRect = PdfRect(
        left = 0f,
        bottom = 0f,
        top = mediaVisualHeight,
        right = mediaVisualWidth,
    )

    /** Same rotation/UserUnit, crop = media: the MediaBox-space frame. */
    private val mediaFrame: PageGeometry by lazy {
        PageGeometry(mediaBox = mediaBox, cropBox = mediaBox, rotation = rotation, userUnit = userUnit)
    }

    /**
     * Maps a point in the normalized **y-up** crop [visualBox] into the normalized
     * **y-up** [mediaVisualBox]. Rotation is identical in both frames, so this is a
     * pure translation; it is the basis of the renderer's MediaBox-space fallback
     * matrix on platforms that report MediaBox-derived page dimensions.
     */
    fun visualToMediaVisual(p: PdfPoint): PdfPoint {
        val cropTopDown = PdfPoint(p.x, visualHeight - p.y)
        val raw = visualToUser(cropTopDown)
        val mediaTopDown = mediaFrame.userToVisual(raw)
        return PdfPoint(mediaTopDown.x, mediaVisualHeight - mediaTopDown.y)
    }

    /**
     * Raw user-space point -> visual point measured from the visible page's **top-left,
     * y-down** (the plan table, raw units).
     */
    fun userToVisual(p: PdfPoint): PdfPoint {
        val c = cropBox
        val x: Float
        val y: Float
        when (rotation) {
            0 -> {
                x = p.x - c.left
                y = c.top - p.y
            }
            90 -> {
                x = p.y - c.bottom
                y = p.x - c.left
            }
            180 -> {
                x = c.right - p.x
                y = p.y - c.bottom
            }
            else -> { // 270
                x = c.top - p.y
                y = c.right - p.x
            }
        }
        return PdfPoint(x, y)
    }

    /**
     * Visual point measured from the visible page's **top-left, y-down** -> raw
     * user-space point (exact inverse of [userToVisual], the plan table).
     */
    fun visualToUser(p: PdfPoint): PdfPoint {
        val c = cropBox
        val u: Float
        val v: Float
        when (rotation) {
            0 -> {
                u = c.left + p.x
                v = c.top - p.y
            }
            90 -> {
                u = c.left + p.y
                v = c.bottom + p.x
            }
            180 -> {
                u = c.right - p.x
                v = c.bottom + p.y
            }
            else -> { // 270
                u = c.right - p.y
                v = c.top - p.x
            }
        }
        return PdfPoint(u, v)
    }

    /** Immutable copy with optional replacements (value-style convenience). */
    fun copy(
        mediaBox: PdfRect = this.mediaBox,
        cropBox: PdfRect = this.cropBox,
        rotation: Int = this.rotation,
        userUnit: Float = this.userUnit,
    ): PageGeometry = PageGeometry(mediaBox, cropBox, rotation, userUnit)

    override fun equals(other: Any?): Boolean =
        other is PageGeometry &&
            mediaBox == other.mediaBox &&
            cropBox == other.cropBox &&
            rotation == other.rotation &&
            userUnit == other.userUnit

    override fun hashCode(): Int {
        var result = mediaBox.hashCode()
        result = 31 * result + cropBox.hashCode()
        result = 31 * result + rotation
        result = 31 * result + userUnit.hashCode()
        return result
    }

    override fun toString(): String =
        "PageGeometry(mediaBox=$mediaBox, cropBox=$cropBox, rotation=$rotation, userUnit=$userUnit)"

    companion object {
        /** Identity geometry: crop == media, no rotation, UserUnit 1. */
        fun identity(mediaBox: PdfRect): PageGeometry = PageGeometry(mediaBox)

        private fun normalizeRotation(rotation: Int): Int {
            val normalized = ((rotation % 360) + 360) % 360
            return if (normalized % 90 == 0) normalized else 0
        }

        private fun effectiveCrop(cropBox: PdfRect, mediaBox: PdfRect): PdfRect {
            val left = max(cropBox.left, mediaBox.left)
            val bottom = max(cropBox.bottom, mediaBox.bottom)
            val right = min(cropBox.right, mediaBox.right)
            val top = min(cropBox.top, mediaBox.top)
            return if (right > left && top > bottom) {
                PdfRect(left = left, bottom = bottom, top = top, right = right)
            } else {
                mediaBox
            }
        }
    }
}