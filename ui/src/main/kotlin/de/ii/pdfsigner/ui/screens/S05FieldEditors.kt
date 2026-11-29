package de.ii.pdfsigner.ui.screens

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
import androidx.compose.ui.Modifier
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
 * S05 — Field editors. Matching state: `form.pdf` with "Address line 2" focused
 * (2 dp primary stroke, caret with the IME open), Country dropdown "Germany"
 * closed with a trailing caret, delivery-preference radios (Home selected), Done
 * commit button, open system IME. Top bar back + overflow (NO share), NO band,
 * NO bottom bar, scrim. Sheet top 430: handle 442, title 480, field 494–546,
 * "Country" 580, field 590–642, "Delivery preference" 668, radios cy 690, Done 710–758.
 *
 * [imeVisible] renders the master's "reference only" IME stand-in below the sheet
 * for matching-state renders; production passes false and resizes with `imePadding`.
 */
@Composable
fun FieldEditorsScreen(
    onDone: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    onFieldTextChange: (String) -> Unit = {},
    onCountryClick: () -> Unit = {},
    onOptionSelect: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.FormPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    fieldLabel: String = "Address line 2",
    fieldText: String = SampleData.Apt5,
    country: String = SampleData.Germany,
    options: List<String> = listOf(SampleData.Home, SampleData.Work),
    selectedOption: String = SampleData.Home,
    imeVisible: Boolean = true,
    onDismissRequest: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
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
        pageContent = { SampleFormPageContent() },
        overlay = {
            SheetOverlay(
                onDismissRequest = onDismissRequest,
                belowSheet = { if (imeVisible) ImePlaceholder() },
            ) {
                PdfSignerSheet(
                    bottomPadding = PdfSignerDimensions.FieldEditorsSheetBottomPadding,
                    navigationBarInset = !imeVisible,
                    paneTitle = fieldLabel,
                ) {
                    Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
                        Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
                        Text(fieldLabel, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                        Spacer(Modifier.height(9.dp))
                        PdfSignerTextField(
                            value = fieldText,
                            onValueChange = onFieldTextChange,
                            modifier = Modifier.fillMaxWidth(),
                            height = PdfSignerDimensions.FieldEditorHeight,
                            borderWidth = 2.dp, // focused: 2 dp primary stroke
                            borderColor = colors.primary,
                            contentDescription = fieldLabel,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(stringResource(R.string.ps_sheet_fields_country), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(7.dp))
                        PdfSignerDropdownField(
                            value = country,
                            onClick = onCountryClick,
                            modifier = Modifier.fillMaxWidth(),
                            contentDescription = stringResource(R.string.ps_sheet_fields_country),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.ps_sheet_fields_delivery), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(9.dp))
                        RadioGroup(options = options, selected = selectedOption, onSelect = onOptionSelect)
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

/** Side-by-side options (S05: Home selected, Work unselected) at a 126 dp pitch from x 24. */
@Composable
private fun RadioGroup(options: List<String>, selected: String, onSelect: (String) -> Unit) {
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
