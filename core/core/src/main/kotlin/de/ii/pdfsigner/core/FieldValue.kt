package de.ii.pdfsigner.core

/**
 * The value a user entered into a single AcroForm field, keyed by the field's
 * **fully qualified name** (e.g. `form1.person.firstName`) wherever the value is
 * stored ([DocState.fieldValues]). Every AcroForm type in scope is supported
 * (D-F2-fields): text, checkbox, radio, dropdown/choice.
 * Signature fields are *not* filled via [FieldValue] — tapping a signature field opens
 * the pen instead (D-F2-sigfield, see [SurfaceLayer.activatePen]); the resulting ink
 * lives in [DocState.inkStrokes].
 */
sealed interface FieldValue {

    /** Text field content (D-F2-fields). */
    data class Text(val text: String) : FieldValue

    /** Checkbox state; toggled by tapping the widget (D-F2-fields). */
    data class Checkbox(val checked: Boolean) : FieldValue

    /**
     * Radio group selection (D-F2-fields): the **on/export value** of the chosen kid
     * widget, stored under the radio group's qualified name.
     */
    data class Radio(val onValue: String) : FieldValue

    /** Dropdown/choice list selection (D-F2-fields): the chosen option's export value. */
    data class Dropdown(val option: String) : FieldValue
}
