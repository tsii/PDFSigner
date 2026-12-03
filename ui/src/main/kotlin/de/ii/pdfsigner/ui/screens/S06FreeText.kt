package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.Dp
import de.ii.pdfsigner.ui.chrome.FreeTextPreviewFrame
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.chrome.FreeTextItemFrame
import de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import de.ii.pdfsigner.ui.chrome.PdfSignerSheet
import de.ii.pdfsigner.ui.chrome.PdfSignerTextField
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.sheetTitle
import de.ii.pdfsigner.ui.theme.stepperLabel

/**
 * S06 — Free-text item. Matching state: `notes.pdf` with one item "Received, thanks!"
 * placed and selected (dashed frame, one handle; 220×64 at page offset (54, 160));
 * sheet with the unfocused field (no caret, no IME), A− / 18 pt / A+ stepper and
 * Done; back + share + overflow, the "Page 3 of 12" top-bar subtitle, NO bottom bar, scrim.
 * Sheet top 640 (276 dp): handle 652, "Free text" 690, field 704–756, "Size" 786, stepper 796–844.
 */
@Composable
fun FreeTextScreen(
    onDone: () -> Unit = {},
    onBack: () -> Unit = {},
    onShare: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    onTextChange: (String) -> Unit = {},
    onSizeChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.NotesPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    text: String = SampleData.ReceivedThanks,
    sizePt: Int = SampleData.SampleTextSizePt,
    sizeRange: ClosedRange<Int> = FreeTextSizeRange,
    onDismissRequest: (() -> Unit)? = null,
    /** T13 wiring: the real document surface (default = plain placeholder page). */
    pageContent: @Composable BoxScope.() -> Unit = {},
    /**
     * T13 wiring: the selected free-text item's frame at its REAL page position —
     * a sized/positioned overlay drawn over the surface (S06 master: dashed frame,
     * one handle, text + caption). `null` keeps the accepted sample overlay
     * (frame at page offset (54, 160), 220×64).
     */
    itemOverlay: (@Composable BoxScope.() -> Unit)? = null,
    /**
     * FR-5 (S06_preview amendment, board-accepted): the placement-preview ghost —
     * the target rect + text at 50% alpha, drawn ABOVE the scrim so the user sees
     * where the text will land; after Done the final item appears EXACTLY there
     * (same anchor/baseline by construction: [FreeTextPreviewFrame] mirrors
     * [FreeTextItemFrame]). `null` = no preview (the accepted pre-FR-5 states).
     */
    previewState: FreeTextPreviewState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_sheet_freetext_title)
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackShareOverflow,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onShare,
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                // FR-16: "Go to page…" is offered on S02 only (this screen keeps the classic menu).
                OverflowMenuItem.GoToPage -> Unit
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        pageContent = pageContent,
        pageOverlay = {
            // ACC FR iteration-2 (board P1): while the PLACEMENT PREVIEW is active
            // (previewState != null) the ghost REPLACES the final item rendering —
            // the master S06_preview shows ONLY the ghost above the scrim (no
            // handle ring, 50% text), so the final item frame must NOT draw under
            // it. Done commits the item back at exactly the ghost's rect.
            val overlay = if (previewState != null) null else itemOverlay
            if (previewState != null) {
                // Ghost active: NOTHING under it (neither the wired item overlay nor
                // the sample fallback) — the ghost is the only item visual.
            } else if (overlay == null) {
                Box(Modifier.offset(54.dp, 160.dp).size(220.dp, 64.dp)) {
                    FreeTextItemFrame(text = text, sizePt = sizePt, modifier = Modifier.fillMaxSize())
                }
            } else {
                overlay()
            }
        },
        overlay = {
            // FR-7 (S06 ghost defect round): the ghost renders in SheetOverlay's
            // OVER-SCRIM slot — ABOVE the document scrim (FR-5: the accepted
            // S06_preview appearance is unchanged — 50% fill/text, FULL-alpha dashed
            // border, no handle, above the rgba(0,0,0,0.32) scrim) but BEFORE the
            // sheet column: the OPAQUE sheet (also in its IME-LIFTED position —
            // imePadding lifts the whole column, which still draws after this slot)
            // always paints over the ghost, so it can never land inside the sheet's
            // bounds. The delivered build drew the ghost AFTER the whole sheet
            // overlay, full-screen unclipped — zoomed, its rect reached the sheet's
            // input field (the client screenshot).
            SheetOverlay(
                onDismissRequest = onDismissRequest,
                overScrim = {
                    previewState?.let { p ->
                        val window = LocalDocumentPageWindow.current
                        if (window != null) {
                            // Slot the ghost into the DOCUMENT window: offset+clip to
                            // the page frame's live root-px rect. The ghost's dp offsets
                            // are PAGE-WINDOW-relative (the surface view's coordinate
                            // space — the SAME space the final item overlay renders in:
                            // AppGraph.freeTextPreviewState derives from
                            // freeTextFrameRectFor), so the ghost lands EXACTLY where
                            // the final item lands (FR-9) and can never paint outside
                            // the document window (FR-7).
                            val density = LocalDensity.current
                            Box(
                                Modifier
                                    .offset { IntOffset(window.left.roundToInt(), window.top.roundToInt()) }
                                    .size(
                                        with(density) { window.width.toDp() },
                                        with(density) { window.height.toDp() },
                                    )
                                    .clipToBounds(),
                            ) {
                                Box(Modifier.offset(p.offsetX, p.offsetY).size(p.width, p.height)) {
                                    FreeTextPreviewFrame(
                                        text = p.text,
                                        sizePt = p.sizePt,
                                        modifier = Modifier.fillMaxSize(),
                                        // FR-9: the SHARED computed style — the same
                                        // zoom/size-scaled style the FINAL item overlay
                                        // renders (AppGraph.freeTextStyleFor feeds both
                                        // freeTextPreviewState and FreeTextFrameOverlay;
                                        // the delivered ghost kept the default 17 sp style
                                        // and diverged from the final item's size).
                                        textStyle = p.textStyle ?: FreeTextItemTextStyle,
                                    )
                                }
                            }
                        }
                        // window == null: the first layout pass has not reported the
                        // document window yet — the ghost paints from that pass on
                        // (it is never hidden once the window exists; FR-5).
                    }
                },
                sheet = {
                    PdfSignerSheet(
                        minHeight = PdfSignerDimensions.FreeTextSheetHeight,
                        paneTitle = title,
                    ) {
                        Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
                            Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
                            Text(title, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                            Spacer(Modifier.height(9.dp))
                            PdfSignerTextField(
                                value = text,
                                onValueChange = onTextChange,
                                modifier = Modifier.fillMaxWidth(),
                                height = PdfSignerDimensions.FieldEditorHeight,
                                contentDescription = title,
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(stringResource(R.string.ps_sheet_freetext_size), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(7.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StepperPill(
                                    label = "A-",
                                    contentDescription = stringResource(R.string.ps_action_smaller_text),
                                    enabled = sizePt > sizeRange.start,
                                    onClick = { onSizeChange((sizePt - 1).coerceIn(sizeRange.start, sizeRange.endInclusive)) },
                                )
                                Spacer(Modifier.width(16.dp))
                                Box(Modifier.width(68.dp), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.ps_size_pt, sizePt), style = MaterialTheme.typography.fieldText, color = colors.onSurface)
                                }
                                StepperPill(
                                    label = "A+",
                                    contentDescription = stringResource(R.string.ps_action_larger_text),
                                    enabled = sizePt < sizeRange.endInclusive,
                                    onClick = { onSizeChange((sizePt + 1).coerceIn(sizeRange.start, sizeRange.endInclusive)) },
                                )
                                Spacer(Modifier.width(24.dp))
                                PdfSignerButton(
                                    text = stringResource(R.string.ps_action_done),
                                    onClick = onDone,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                },
            )
        },
    )
}

/**
 * FR-5: the placement-preview ghost's state (target rect + text). FR-7: the offsets
 * are PAGE-WINDOW-relative — the document window's origin is added by the slot that
 * clips the ghost to the window. FR-9: [textStyle] carries the SHARED computed style
 * (the zoom/size-scaled [FreeTextItemTextStyle] the final item overlay renders);
 * `null` = the default master style (matching-state renders).
 */
data class FreeTextPreviewState(
    val offsetX: Dp,
    val offsetY: Dp,
    val width: Dp,
    val height: Dp,
    val text: String,
    val sizePt: Int,
    val textStyle: TextStyle? = null,
)
/** Default free-text size range in points (the master shows 18 pt; not specified by the masters — open question in reports/T13a.md). */
val FreeTextSizeRange: ClosedRange<Int> = 6..72

/** Stepper pill of S06: 52×48 `surfaceContainerHighest` full pill, 16 sp `onSurface` label. */
@Composable
fun StepperPill(label: String, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val alpha = if (enabled) 1f else 0.38f
    Box(
        Modifier
            .size(52.dp, PdfSignerDimensions.ButtonHeight)
            .clip(PdfSignerShape.pill)
            .background(colors.surfaceContainerHighest.copy(alpha = alpha), PdfSignerShape.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.stepperLabel,
            color = colors.onSurface.copy(alpha = alpha),
        )
    }
}
