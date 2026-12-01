package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.tiny

/**
 * Selection handle of the masters: `primary` disc r 10 with an `onPrimary` dot r 4
 * (S04b `<circle cx='90' cy='300' r='10' fill='#6750A4'/>` + `<circle … r='4' fill='#FFFFFF'/>`;
 * dark inner dot `#381E72` = onPrimary). Drawn outside the frame bounds by its
 * radius — callers must not clip the frame.
 */
private fun DrawScope.drawHandle(centre: Offset, primary: Color, dot: Color) {
    drawCircle(primary, PdfSignerDimensions.HandleRadius.toPx(), centre)
    drawCircle(dot, PdfSignerDimensions.HandleDotRadius.toPx(), centre)
}

/**
 * Dashed frame centred ON the box edge like the SVG: the masters draw the frame as
 * an SVG `rect stroke`, which straddles the rect edge (OW-59, T13 wiring fix — the
 * earlier half-width inset drew the stroke 1 dp INSIDE the box).
 */
private fun DrawScope.drawDashedFrame(colour: Color, width: Float, dash: FloatArray, corner: Float) {
    drawRoundRect(
        color = colour,
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(dash)),
    )
}

/**
 * Placed-signature frame of S04b: dashed `primary` 2 dp (6/4), rx 6, four corner
 * handles. Sized and positioned by the caller (master: x 90–290, y 300–380 on the
 * page, i.e. 200×80 at page offset (54, 160)); [modifier] must carry that size
 * (e.g. `fillMaxSize()` inside the caller's sized box) — the frame and handles are
 * drawn to the layout bounds (an unsized call draws nothing but a handle pile at
 * the origin; found in T13a-R1 once the sheet no longer covered the page).
 * S04b has no scrim so the page stays directly draggable.
 */
@Composable
fun SignaturePlacementFrame(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.drawBehind {
            val width = 2.dp.toPx()
            drawDashedFrame(colors.primary, width, floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 6.dp.toPx())
            drawHandle(Offset(0f, 0f), colors.primary, colors.onPrimary)
            drawHandle(Offset(size.width, 0f), colors.primary, colors.onPrimary)
            drawHandle(Offset(0f, size.height), colors.primary, colors.onPrimary)
            drawHandle(Offset(size.width, size.height), colors.primary, colors.onPrimary)
        },
    )
}

/** 17 sp `onPrimaryContainer` item text (S06 `<text x='110' y='330' font-size='17'>`). */
val FreeTextItemTextStyle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp)

/**
 * FR-5 fidelity metrics — the ONE source of the item's content geometry, shared by
 * the FINAL [FreeTextItemFrame] and the PLACEMENT PREVIEW [FreeTextPreviewFrame]:
 * the preview's anchor/baseline is byte-identical to the final state BY
 * CONSTRUCTION (same paddings, same text style, same caption rhythm). Master:
 * content at x+20 / y+14 (110/330 = 90+20 / 300+30), caption gap 8, rx 6.
 */
object FreeTextFrameMetrics {
    val contentPaddingStart = 20.dp
    val contentPaddingTop = 14.dp
    val captionGap = 8.dp
    val cornerRadius = 6.dp
    val previewAlpha = 0.5f
    val strokeWidth = 2.dp
    val dashOn = 6.dp
    val dashOff = 4.dp
}

/**
 * Free-text item of S06: 220×64 `primaryContainer` box, dashed `primary` 2 dp (6/4),
 * rx 6, one top-left handle, the text (17 sp) and the "18 pt — drag to move" caption
 * (11 sp) at x +20 / y +14. Sized and positioned by the caller (master: page offset
 * (54, 160), 220×64); [modifier] must carry that size (e.g. `fillMaxSize()` inside the
 * caller's sized box) — without it the box wraps its text (T13a-R1).
 */
@Composable
fun FreeTextItemFrame(
    text: String,
    sizePt: Int,
    modifier: Modifier = Modifier,
    /**
     * ACC3 F8: the item text at its REAL on-screen size (the wired app passes the
     * zoom-scaled text style; default = the master's 17 sp matching state).
     */
    textStyle: TextStyle = FreeTextItemTextStyle,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .background(colors.primaryContainer, PdfSignerShape.frame)
            .drawBehind {
                val width = 2.dp.toPx()
                drawDashedFrame(colors.primary, width, floatArrayOf(FreeTextFrameMetrics.dashOn.toPx(), FreeTextFrameMetrics.dashOff.toPx()), FreeTextFrameMetrics.cornerRadius.toPx())
                drawHandle(Offset(0f, 0f), colors.primary, colors.onPrimary)
            },
    ) {
        Column(Modifier.padding(start = FreeTextFrameMetrics.contentPaddingStart, top = FreeTextFrameMetrics.contentPaddingTop)) {
            Text(text, style = textStyle, color = colors.onPrimaryContainer, maxLines = 1)
            Spacer(Modifier.height(FreeTextFrameMetrics.captionGap))
            Text(
                text = stringResource(R.string.ps_freetext_item_hint, sizePt),
                style = MaterialTheme.typography.tiny,
                color = colors.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}

/**
 * FR-5 (S06_preview amendment, board-accepted): the free-text PLACEMENT PREVIEW —
 * the same box content as the final [FreeTextItemFrame] at the SAME anchor/baseline
 * (the fidelity requirement: Done lands the text exactly where the preview showed),
 * but: background at 50% alpha, text + caption at 50% alpha, the dashed border at
 * FULL alpha, and NO handle (non-interactive ghost). Master: x90 y300 w220 h64,
 * rx6, fill #EADDFF at fill-opacity 0.5, stroke #6750A4 2dp dash 6/4; text x110
 * y330 17sp #21005D at opacity 0.5; caption y352 11sp 0.5. Drawn ABOVE the scrim.
 */
@Composable
fun FreeTextPreviewFrame(
    text: String,
    sizePt: Int,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = FreeTextItemTextStyle,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .drawBehind {
                val width = 2.dp.toPx()
                // 50% background first, then the FULL-alpha dashed border on top.
                drawRoundRect(
                    color = colors.primaryContainer.copy(alpha = 0.5f),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    size = size,
                )
                drawDashedFrame(colors.primary, width, floatArrayOf(FreeTextFrameMetrics.dashOn.toPx(), FreeTextFrameMetrics.dashOff.toPx()), FreeTextFrameMetrics.cornerRadius.toPx())
            },
    ) {
        Column(Modifier.padding(start = FreeTextFrameMetrics.contentPaddingStart, top = FreeTextFrameMetrics.contentPaddingTop).alpha(FreeTextFrameMetrics.previewAlpha)) {
            Text(text, style = textStyle, color = colors.onPrimaryContainer, maxLines = 1)
            Spacer(Modifier.height(FreeTextFrameMetrics.captionGap))
            Text(
                text = stringResource(R.string.ps_freetext_item_hint, sizePt),
                style = MaterialTheme.typography.tiny,
                color = colors.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}
