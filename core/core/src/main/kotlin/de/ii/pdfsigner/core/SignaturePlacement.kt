package de.ii.pdfsigner.core

/**
 * A placed instance of the **single saved signature** (D-F3-store): the user taps a
 * position to insert it, then can move and rescale (drag/pinch) before the placement
 * is finalized. The stored signature's own pixels live in the signature store; only
 * the placement is document state.
 */
data class SignaturePlacement(
    /** 0-based page the signature is placed on. */
    val page: Int,
    /**
     * Placement center in user-space coordinates (the anchor the drag gesture moves).
     */
    val position: PdfPoint,
    /**
     * Uniform scale factor applied to the saved signature's natural size in
     * user-space units; 1.0 = natural size. Driven by the pinch gesture.
     */
    val scale: Float,
    /** Clockwise rotation of the placement, in degrees. */
    val rotationDegrees: Float,
)
