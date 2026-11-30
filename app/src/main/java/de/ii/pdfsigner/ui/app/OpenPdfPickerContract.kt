package de.ii.pdfsigner.ui.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

/**
 * The two SAF picker launch entries of the app (DR-1):
 * - [S01_PILL] — the "Open PDF" pill on the empty state (S01);
 * - [TOP_BAR_OVERFLOW] — the overflow (hamburger) menu item "Open PDF" on every
 *   document screen (S02–S07).
 *
 * delivered build (candidate 89da730) launched BOTH entries through
 * [androidx.activity.result.contract.ActivityResultContracts.OpenDocument] — ONE
 * launch site, hence one intent for both sites. That contract builds
 * `ACTION_OPEN_DOCUMENT` with the wildcard type plus `EXTRA_MIME_TYPES` and —
 * crucially — WITHOUT `CATEGORY_OPENABLE` (the androidx omission, verified against
 * activity-1.13.0 bytecode). The platform contract for `ACTION_OPEN_DOCUMENT`
 * documents the openable category and an explicit MIME type; [openPdfPickerIntent]
 * restores that idiom for BOTH entries (D-R1: the S01 entry now constructs the
 * platform-documented variant — explicit `application/pdf` as the type AND as
 * `EXTRA_MIME_TYPES`, so a provider that ignores `EXTRA_MIME_TYPES` filtering still
 * sees the PDF type, and the openable category is present).
 *
 * The entry labels the launching site only — the two entries construct EQUIVALENT
 * intents by construction (one source, one builder); [OpenPdfEntry] exists so the
 * R1 witness can pin that equivalence per entry, and any future divergence of one
 * entry shows up as a code change against this documented parity.
 */
enum class OpenPdfEntry { S01_PILL, TOP_BAR_OVERFLOW }

/**
 * The one SAF open contract behind BOTH entries (DR-1): the intent comes from
 * [openPdfPickerIntent] (platform-documented idiom); the nullable output and result
 * parsing mirror [androidx.activity.result.contract.ActivityResultContracts.OpenDocument]
 * (activity 1.13 tightened the base `parseResult` to a non-null return type, so the
 * output type parameter carries the nullability — a cancelled pick parses to null).
 */
class OpenPdfDocumentContract : ActivityResultContract<OpenPdfEntry, Uri?>() {

    override fun createIntent(context: Context, input: OpenPdfEntry): Intent =
        openPdfPickerIntent(input)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

/**
 * The platform-documented `ACTION_OPEN_DOCUMENT` intent for PDFs (DR-1):
 * `CATEGORY_OPENABLE` + explicit `application/pdf` type + the same value as
 * `EXTRA_MIME_TYPES`. One builder for both entries — see [OpenPdfEntry].
 */
fun openPdfPickerIntent(entry: OpenPdfEntry): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
    addCategory(Intent.CATEGORY_OPENABLE)
    type = PDF_MIME
    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(PDF_MIME))
}

private const val PDF_MIME = "application/pdf"
