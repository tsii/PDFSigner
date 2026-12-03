package de.ii.pdfsigner.forms

/**
 * Pure A-/A+ font-size ladder for form-field text (FR-13, design paper
 * reports/DESIGN_FORM_FIELDS.md §3): **±1 pt per step**, hard range **6..72 pt**.
 *
 * No Android and no PDF-engine dependencies — a pure function set the UI steppers
 * bind to and unit tests exercise without Robolectric. The bounds are the LADDER's
 * hard range (A- taps clamp at 6, A+ taps clamp at 72); the smaller 8..24 clamp of
 * the computed DEFAULT rule is the engine's separate concern
 * ([PdfBoxFormEngine.resolvedTextSize]) — a user-driven size may legitimately leave
 * that default band.
 */
object TextSizeLadder {

    /** Hard minimum of the A-/A+ ladder (pt), design paper §3. */
    const val MIN_PT = 6f

    /** Hard maximum of the A-/A+ ladder (pt), design paper §3. */
    const val MAX_PT = 72f

    /** Step size per A-/A+ tap, always ±1 pt. */
    const val STEP_PT = 1f


    /** One A- tap: −1 pt, clamped at the ladder's hard minimum. */
    fun decrease(sizePt: Float): Float = (sizePt - STEP_PT).coerceAtLeast(MIN_PT)

    /** One A+ tap: +1 pt, clamped at the ladder's hard maximum. */
    fun increase(sizePt: Float): Float = (sizePt + STEP_PT).coerceAtMost(MAX_PT)

    /** Coerces any candidate size into the ladder's hard range (editor-state hygiene). */
    fun clamp(sizePt: Float): Float = sizePt.coerceIn(MIN_PT, MAX_PT)

    /** True when A- is exhausted (stepper disabled, UI contract). */
    fun isAtMin(sizePt: Float): Boolean = sizePt <= MIN_PT

    /** True when A+ is exhausted (stepper disabled, UI contract). */
    fun isAtMax(sizePt: Float): Boolean = sizePt >= MAX_PT
}
