package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.PdfSignerTheme
import de.ii.pdfsigner.ui.theme.fieldText

/**
 * Text field of the masters (brief §Component forms: "Text fields r 4; focused field
 * 2 dp primary stroke"), built on [BasicTextField] so IME, cursor and selection are
 * stock while the box follows the measured forms:
 * - S05 focused editor 364×52, page fill, 2 dp primary stroke, text 15 sp `onSurface` at x +12;
 * - S06 unfocused editor 364×52, page fill, 1 dp `outlineVariant`;
 * - S07 filename 292×48, page fill, 1 dp `outlineVariant`, 14 sp `onSurfaceVariant` at x +16, trailing edit icon;
 * - S02 page jump 56×48, no fill, 1 dp `outline`, 15 sp centred.
 *
 * The caret is Compose's (primary) and shows when the field is focused; the masters
 * draw it only with the IME visible (S05) and never on unfocused fields (S06).
 */
@Composable
fun PdfSignerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = PdfSignerDimensions.TextFieldHeight,
    fill: Color = PdfSignerTheme.palette.page,
    borderWidth: Dp = 1.dp,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    textStyle: TextStyle = MaterialTheme.typography.fieldText,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    textAlign: TextAlign = TextAlign.Start,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    imeAction: ImeAction? = null,
    trailing: (@Composable () -> Unit)? = null,
    contentDescription: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = PdfSignerShape.textField
    val innerAlignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .height(height)
            .background(fill, shape)
            .border(borderWidth, borderColor, shape)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle.copy(color = textColor, textAlign = textAlign),
        keyboardOptions = if (imeAction != null) keyboardOptions.copy(imeAction = imeAction) else keyboardOptions,
        singleLine = singleLine,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { innerTextField ->
            Row(
                Modifier.fillMaxWidth().height(height).padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = innerAlignment) { innerTextField() }
                if (trailing != null) {
                    trailing()
                }
            }
        },
    )
}

/**
 * Closed dropdown field of S05 ("Germany", trailing `arrow_drop_down` caret at the
 * field end, 16 dp inset): 52 dp, page fill, 1 dp `outlineVariant`, 15 sp `onSurface`
 * at x +12. Tapping reports [onClick]; the open option list is an explicit non-goal
 * of the masters.
 */
@Composable
fun PdfSignerDropdownField(
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = PdfSignerDimensions.FieldEditorHeight,
    contentDescription: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = PdfSignerShape.textField
    Row(
        modifier
            .height(height)
            .background(PdfSignerTheme.palette.page, shape)
            .border(1.dp, colors.outlineVariant, shape)
            .clickable(role = Role.DropdownList, onClick = onClick)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, style = MaterialTheme.typography.fieldText, color = colors.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Icon(
            imageVector = PdfSignerIcons.DropDown,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(PdfSignerDimensions.IconSize),
        )
    }
}
