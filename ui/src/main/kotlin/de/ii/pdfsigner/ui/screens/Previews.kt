package de.ii.pdfsigner.ui.screens
import de.ii.pdfsigner.ui.placeholder.SampleData
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import de.ii.pdfsigner.ui.placeholder.PlaceholderInkStroke
import de.ii.pdfsigner.ui.placeholder.PlaceholderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import de.ii.pdfsigner.ui.theme.PdfSignerTheme

// Compose previews of all eight screen skeletons in the master viewport (412×916).
// System bars are not drawn in previews, so the status-bar inset is 0 here and
// chrome sits 24 dp higher than in the masters; the ACC comparison uses the
// :ui-preview harness on an emulator (reports/T13a.md).

/**
 * FR-5 (S06_preview) matching state — the master's ghost rect, expressed in the
 * PAGE-WINDOW-relative space the ghost slot consumes (FR-7: the ghost is slotted
 * into the document window; window origin x 36 / y 140 + (54, 160) = the master's
 * on-screen x 90 / y 300, 220×64).
 */
val S06PreviewSampleState = FreeTextPreviewState(
    offsetX = 54.dp,
    offsetY = 160.dp,
    width = 220.dp,
    height = 64.dp,
    text = SampleData.ReceivedThanks,
    sizePt = SampleData.SampleTextSizePt,
)

/** All screens of the approved masters (S01–S07 + S04b) with their matching-state defaults. */
enum class PreviewScreen(val id: String) {
    S01("S01"), S02("S02"), S03("S03"), S04("S04"), S04b("S04b"),
    /** DR-4/S04c: the recapture review variant (accepted master `S04c_signature_recapture_{light,dark}.svg`). */
    S04c("S04c"), S05("S05"), S06("S06"), S07("S07"),
    /** FR-4: S04b + the visible Cancel pill (accepted amendment master `S04b_cancel_*`). */
    S04bc("S04bc"),
    /** FR-5: S06 + the 50% placement preview ghost (accepted amendment master `S06_preview_*`). */
    S06p("S06p");

    @Composable
    fun Content() {
        when (this) {
            S01 -> OpenEmptyScreen(onOpenPdf = {})
            S02 -> DocumentSurfaceScreen()
            S03 -> PenSheetScreen()
            S04 -> SignatureCaptureScreen()
            S04b -> SignaturePlacementScreen()
            S04c -> SignatureCaptureScreen(
                // Matching state: a STORED signature is shown in the box ("shown as
                // placed") — the sample capture ink stands in for the saved ink.
                reviewVariant = true,
                savedInkContent = { PlaceholderInkStroke(PlaceholderStroke.Capture, Modifier.fillMaxSize()) },
            )
            S05 -> FieldEditorsScreen(requestFieldFocus = true) // OW-60: caret renders as the master shows
            S06 -> FreeTextScreen()
            S07 -> ExportShareScreen()
            // FR-4 (S04b_cancel): the accepted amendment matching state — Cancel
            // wired (portrait triple row / landscape stacked pills).
            S04bc -> SignaturePlacementScreen(onCancel = {}, onDelete = {}, onDone = {})
            // FR-5 (S06_preview): the accepted amendment matching state — the ghost
            // at the master's sample rect (page-relative (54, 160) 220x64 → on-screen
            // x90 y300 through the document window origin), text + caption 50%.
            S06p -> FreeTextScreen(previewState = S06PreviewSampleState)
        }
    }

    companion object {
        fun fromId(id: String?): PreviewScreen = entries.firstOrNull { it.id == id } ?: S02
    }
}

@Preview(name = "S01 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S01Light() = PreviewFrame(dark = false) { PreviewScreen.S01.Content() }

@Preview(name = "S01 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S01Dark() = PreviewFrame(dark = true) { PreviewScreen.S01.Content() }

@Preview(name = "S02 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S02Light() = PreviewFrame(dark = false) { PreviewScreen.S02.Content() }

@Preview(name = "S02 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S02Dark() = PreviewFrame(dark = true) { PreviewScreen.S02.Content() }

@Preview(name = "S03 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S03Light() = PreviewFrame(dark = false) { PreviewScreen.S03.Content() }

@Preview(name = "S03 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S03Dark() = PreviewFrame(dark = true) { PreviewScreen.S03.Content() }

@Preview(name = "S04 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S04Light() = PreviewFrame(dark = false) { PreviewScreen.S04.Content() }

@Preview(name = "S04 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S04Dark() = PreviewFrame(dark = true) { PreviewScreen.S04.Content() }

@Preview(name = "S04b light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S04bLight() = PreviewFrame(dark = false) { PreviewScreen.S04b.Content() }

@Preview(name = "S04b dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S04bDark() = PreviewFrame(dark = true) { PreviewScreen.S04b.Content() }

@Preview(name = "S05 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S05Light() = PreviewFrame(dark = false) { PreviewScreen.S05.Content() }

@Preview(name = "S05 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S05Dark() = PreviewFrame(dark = true) { PreviewScreen.S05.Content() }

@Preview(name = "S06 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S06Light() = PreviewFrame(dark = false) { PreviewScreen.S06.Content() }

@Preview(name = "S06 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S06Dark() = PreviewFrame(dark = true) { PreviewScreen.S06.Content() }

@Preview(name = "S07 light", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S07Light() = PreviewFrame(dark = false) { PreviewScreen.S07.Content() }

@Preview(name = "S07 dark", widthDp = 412, heightDp = 916, showBackground = true)
@Composable
private fun S07Dark() = PreviewFrame(dark = true) { PreviewScreen.S07.Content() }

/** Theme + surface in the master viewport. */
@Composable
fun PreviewFrame(dark: Boolean, content: @Composable () -> Unit) {
    PdfSignerTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}
