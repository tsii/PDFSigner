package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import de.ii.pdfsigner.ui.chrome.PdfSignerDropdownField
import de.ii.pdfsigner.ui.chrome.PdfSignerRadioRow
import de.ii.pdfsigner.ui.chrome.PdfSignerRadioRowHeights
import de.ii.pdfsigner.ui.chrome.PdfSignerRadioRowSlot
import de.ii.pdfsigner.ui.chrome.PdfSignerSheet
import de.ii.pdfsigner.ui.chrome.PdfSignerTextField
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.placeholder.ImePlaceholder
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.placeholder.SampleFormPageContent
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.sheetTitle

/**
 * One editor of the S05 field-editors sheet, driven by the tapped form field
 * (T13 wiring): the text editor, the dropdown editor and the radio-group editor the
 * masters draw — production passes exactly the editors the field needs
 * ([FieldEditorsScreen.editors]); the default keeps the accepted matching state.
 */
sealed interface FieldEditor {

    /** Focused text editor: 2 dp primary stroke + caret (the S05 "Address line 2" state). */
    data class Text(
        val label: String,
        val value: String,
        val onValueChange: (String) -> Unit,
        val focused: Boolean = false,
    ) : FieldEditor

    /** Dropdown editor: label + closed dropdown field with a trailing caret. */
    data class Dropdown(
        val label: String,
        val value: String,
        val options: List<String>,
        val onOptionSelect: (String) -> Unit,
    ) : FieldEditor

    /** Radio group editor: label + side-by-side options at a 126 dp pitch. */
    data class Radio(
        val label: String,
        val options: List<String>,
        val selected: String?,
        val onOptionSelect: (String) -> Unit,
    ) : FieldEditor
}

/**
 * S05 — Field editors. Matching state: `form.pdf` with "Address line 2" focused
 * (2 dp primary stroke, caret with the IME open), Country dropdown "Germany"
 * closed with a trailing caret, delivery-preference radios (Home selected), Done
 * commit button, open system IME. Top bar back + overflow (NO share), NO band,
 * NO bottom bar, scrim. Sheet top 430: handle 442, title 480, field 494–546,
 * "Country" 580, field 590–642, "Delivery preference" 668, radios cy 690, Done 710–758.
 *
 * [imeVisible] renders the master's "reference only" IME stand-in below the sheet
 * for matching-state renders; production passes false and resizes with `imePadding`.
 *
 * T13 wiring: [editors] carries the tapped field's real editors; `null` keeps the
 * accepted sample trio ([SampleData] values) so matching-state renders are unchanged.
 * [pageContent] hosts the real document surface (default = the sample form page).
 */
@Composable
fun FieldEditorsScreen(
    onDone: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.FormPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    imeVisible: Boolean = true,
    onDismissRequest: (() -> Unit)? = null,
    editors: List<FieldEditor>? = null,
    pageContent: @Composable BoxScope.() -> Unit = { SampleFormPageContent() },
    /**
     * OW-60 (T13 preview harness): focus the first text editor after composition so
     * the CARET renders as the S05 master shows it — used by the :ui-preview capture
     * harness (capture within 500 ms of focus). ACC3 F7: production passes `true` as
     * well — the master's S05 state is the focused field with the IME OPEN (the
     * sheet lifts above it via the overlay's `imePadding`; the user never types blind).
     */
    requestFieldFocus: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val resolved = editors ?: sampleEditors()
    val paneTitle = resolved.firstOrNull()?.let { editorLabel(it) }
        ?: stringResource(R.string.ps_sheet_fields_title)
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackOverflow,
        showBand = false,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onExportShare, // not reachable on S05: the chrome has no share action
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        pageContent = pageContent,
        overlay = {
            SheetOverlay(
                onDismissRequest = onDismissRequest,
                belowSheet = { if (imeVisible) ImePlaceholder() },
            ) {
                PdfSignerSheet(
                    bottomPadding = PdfSignerDimensions.FieldEditorsSheetBottomPadding,
                    navigationBarInset = !imeVisible,
                    paneTitle = paneTitle,
                ) {
                    Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
                        Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
                        Text(paneTitle, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                        Spacer(Modifier.height(9.dp))
                        resolved.forEachIndexed { index, editor ->
                            if (index > 0) {
                                // ACC4 R3: the master's inter-group gaps are NOT uniform —
                                // 22 dp after the text field (field→"Country" ≈ 24 dp), but
                                // only ≈16 dp after the dropdown ("Germany"→"Delivery
                                // preference"); the old flat 22 dp made the sheet 7–9 dp too
                                // tall (master content 346 dp, IME-normalised top 430).
                                Spacer(
                                    Modifier.height(
                                        if (resolved[index - 1] is FieldEditor.Dropdown) {
                                            PdfSignerDimensions.FieldGroupGapAfterDropdown
                                        } else {
                                            PdfSignerDimensions.FieldGroupGap
                                        },
                                    ),
                                )
                            }
                            EditorSlot(editor, requestFocus = requestFieldFocus && index == 0)
                        }
                        Spacer(Modifier.height(10.dp))
                        PdfSignerButton(
                            text = stringResource(R.string.ps_action_done),
                            onClick = onDone,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    )
}

/** The accepted sample trio (S05 matching state) — the default when [FieldEditorsScreen.editors] is null. */
@Composable
private fun sampleEditors(): List<FieldEditor> {
    var text by remember { mutableStateOf(SampleData.Apt5) }
    var country by remember { mutableStateOf(SampleData.Germany) }
    var delivery by remember { mutableStateOf<String?>(SampleData.Home) }
    return listOf(
        FieldEditor.Text(
            label = "Address line 2",
            value = text,
            onValueChange = { text = it },
            focused = true,
        ),
        FieldEditor.Dropdown(
            label = stringResource(R.string.ps_sheet_fields_country),
            value = country,
            options = listOf("Germany", "Austria", "Switzerland"),
            onOptionSelect = { country = it },
        ),
        FieldEditor.Radio(
            label = stringResource(R.string.ps_sheet_fields_delivery),
            options = listOf(SampleData.Home, SampleData.Work),
            selected = delivery,
            onOptionSelect = { delivery = it },
        ),
    )
}

@Composable
private fun editorLabel(editor: FieldEditor): String = when (editor) {
    is FieldEditor.Text -> editor.label
    is FieldEditor.Dropdown -> editor.label
    is FieldEditor.Radio -> editor.label
}

/** One editor slot with the S05 spacing (label caption → editor). */
@Composable
private fun EditorSlot(editor: FieldEditor, requestFocus: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    if (requestFocus) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            try {
                focusRequester.requestFocus()
            } catch (_: IllegalStateException) {
                // not focusable yet — the preview harness retries on the next frame
            }
        }
    }
    when (editor) {
        is FieldEditor.Text -> PdfSignerTextField(
            value = editor.value,
            onValueChange = editor.onValueChange,
            modifier = Modifier
                .then(if (requestFocus) Modifier.focusRequester(focusRequester) else Modifier)
                .fillMaxWidth(),
            height = PdfSignerDimensions.FieldEditorHeight,
            borderWidth = if (editor.focused) 2.dp else 1.dp,
            borderColor = if (editor.focused) colors.primary else colors.outlineVariant,
            contentDescription = editor.label,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        is FieldEditor.Dropdown -> {
            Text(editor.label, style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(7.dp))
            PdfSignerDropdownField(
                value = editor.value,
                onClick = { editor.options.firstOrNull { it != editor.value }?.let(editor.onOptionSelect) },
                modifier = Modifier.fillMaxWidth(),
                contentDescription = editor.label,
            )
        }
        is FieldEditor.Radio -> {
            Text(editor.label, style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(9.dp))
            RadioGroup(options = editor.options, selected = editor.selected, onSelect = editor.onOptionSelect)
        }
    }
}

/** Side-by-side options (S05: Home selected, Work unselected) at a 126 dp pitch from x 24. */
@Composable
private fun RadioGroup(options: List<String>, selected: String?, onSelect: (String) -> Unit) {
    Row(Modifier.selectableGroup()) {
        options.forEach { option ->
            Column(Modifier.width(126.dp)) {
                PdfSignerRadioRowSlot(PdfSignerRadioRowHeights.SingleLine) {
                    PdfSignerRadioRow(
                        label = option,
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        modifier = Modifier.fillMaxWidth(),
                        slotWidth = 36.dp,
                        labelGap = 0.dp,
                        leadingInset = 2.dp, // S05: disc cx 44 = 24 + 2 + 18, label at x 62
                    )
                }
            }
        }
    }
}
