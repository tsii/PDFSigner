package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBar
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.theme.appBarTitle
import de.ii.pdfsigner.ui.theme.body

/**
 * S01 — Open / empty state. Top bar with the "PDF Signer" title only (no back,
 * share or overflow), no band, no bottom bar, no scrim. Centred: the document
 * illustration (100×132 at y 280), "No document open" (22 sp, baseline 460), two
 * 14 sp `onSurfaceVariant` lines (baselines 488 / 508) and a single filled
 * "Open PDF" pill (120×48 at y 540).
 */
@Composable
fun OpenEmptyScreen(
    onOpenPdf: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().background(colors.surface)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            PdfSignerTopBar(title = stringResource(R.string.ps_app_name), chrome = PdfSignerTopBarChrome.TitleOnly)
            Spacer(Modifier.height(192.dp)) // illustration top 280 − bar bottom 88
            EmptyDocumentIllustration(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(28.dp)) // → title line top ≈ 439.6, baseline 460
            Text(
                text = stringResource(R.string.ps_empty_title),
                style = MaterialTheme.typography.appBarTitle,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.ps_empty_body_1) + "\n" + stringResource(R.string.ps_empty_body_2),
                style = MaterialTheme.typography.body,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(29.dp)) // → button top 540
            PdfSignerButton(
                text = stringResource(R.string.ps_action_open_pdf),
                onClick = onOpenPdf,
                modifier = Modifier
                    .width(120.dp)
                    .align(Alignment.CenterHorizontally),
            )
        }
    }
}

/**
 * Empty-state illustration of S01: 100×132 outlined sheet (3 dp `outline`, rx 8) with a
 * `primaryContainer` header (28 dp) and three 4 dp `outline` text lines.
 */
@Composable
private fun EmptyDocumentIllustration(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.ps_empty_illustration)
    Canvas(
        modifier
            .size(100.dp, 132.dp)
            .semantics { contentDescription = description },
    ) {
        val header = 28.dp.toPx()
        val radius = 8.dp.toPx()
        drawRoundRect(colors.outline, style = Stroke(3.dp.toPx()), cornerRadius = CornerRadius(radius, radius))
        drawRoundRect(
            color = colors.primaryContainer,
            size = Size(size.width, header),
            cornerRadius = CornerRadius(radius, radius),
        )
        val lineStroke = 4.dp.toPx()
        val x0 = 30.dp.toPx()
        val x1 = 70.dp.toPx()
        val x2 = 54.dp.toPx()
        for ((y, end) in listOf(64.dp.toPx() to x1, 80.dp.toPx() to x1, 96.dp.toPx() to x2)) {
            drawLine(colors.outline, Offset(x0, y), Offset(end, y), strokeWidth = lineStroke, cap = StrokeCap.Round)
        }
    }
}
