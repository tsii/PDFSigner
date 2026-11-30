package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import de.ii.pdfsigner.font.FontFaceMapper

/**
 * OW-17, duty D-F2-font (T6 stages 2–3): maps an AcroForm **font resource name**
 * (`/DA` `Tf` name, e.g. `Helv`) to the real typeface face via the document's `/DR`
 * (default resources) — a `COSName` lookup in the AcroForm's font dictionary
 * (`acroForm.defaultResources.getFont(name)` → `PDFont`, T9R feed-forward pattern).
 *
 * Returns `null` when the document has no AcroForm/`/DR`, or the name is missing from
 * it (T9R evidence: a `/DA` name missing from `/DR` leaves the widget appearance-less;
 * the resolver then keeps the raw name as evidence). Never throws — an unreadable `/DR`
 * maps to `null` (lenient, like the rest of the resolution chain).
 */
class PdfBoxFontFaceMapper(private val acroForm: PDAcroForm?) : FontFaceMapper {

    override fun map(resourceName: String): String? {
        val form = acroForm ?: return null
        return try {
            form.defaultResources?.getFont(COSName.getPDFName(resourceName))?.name
        } catch (e: Exception) {
            null // unreadable /DR entry is not a resolution failure (lenient chain)
        }
    }
}
