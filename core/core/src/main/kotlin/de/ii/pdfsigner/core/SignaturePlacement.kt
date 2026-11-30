package de.ii.pdfsigner.core

/**
 * A placed instance of the **single saved signature** (D-F3-store): the user taps a
 * position to insert it, then can move and rescale (drag/pinch) before the placement
 * is finalized. The stored signature's own pixels live in the signature store; only
 * the placement is document state.
 *
 * **Natural size (OW-1 pin, T8):** [scale] is relative to the saved signature's own
 * **capture-time ink bounding box**: the axis-aligned bounding box, in PDF user space,
 * over every captured stroke point expanded by half that point's own stroke width
 * (the round-cap ink extent of the stored vector [InkStroke] set — the geometry the
 * ink path commits, no bitmap involved). The captured [InkStroke] geometry **is** the
 * natural size — no capture-time device density, surface zoom or capture-sheet size
 * participates. `scale = 1.0` renders the stored vector strokes at exactly their
 * capture-time size, centred on [position]; [scale] scales that natural size uniformly
 * about [position]; [rotationDegrees] rotates it clockwise about [position].
 */
data class SignaturePlacement(
    /** 0-based page the signature is placed on. */
    val page: Int,
    /**
     * Placement center in user-space coordinates (the anchor the drag gesture moves).
     */
    val position: PdfPoint,
    /**
     * Uniform scale factor applied to the saved signature's **natural size** (OW-1 pin,
     * see class KDoc: the capture-time ink bounding box in PDF user space) in
     * user-space units; 1.0 = natural size (capture scale). Driven by the pinch gesture.
     */
    val scale: Float,
    /** Clockwise rotation of the placement, in degrees. */
    val rotationDegrees: Float,
)
