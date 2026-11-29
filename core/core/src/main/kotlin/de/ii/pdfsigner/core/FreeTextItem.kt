package de.ii.pdfsigner.core

/**
 * A free-text item typed directly onto the page (D-F4-freetext): the user taps a
 * position, then types.
 *
 * The **default font size is inferred from the surrounding text** of the page via the
 * same three-stage resolution as form fields ([FontResolver], D-F2-font); the user can
 * adjust the size per item ([fontSizePt]). Free-text items are part of the document
 * state and are exported like all other fill content (D-F5-export-flat,
 * D-F5-export-form).
 */
data class FreeTextItem(
    /** 0-based page the item sits on. */
    val page: Int,
    /** The typed text; may be multi-line ('\n' separators). */
    val text: String,
    /** Font size in points (user-space units, 1/72"). */
    val fontSizePt: Float,
    /**
     * Anchor position in user-space coordinates: the left edge of the text on its
     * first line's baseline.
     */
    val position: PdfPoint,
)
