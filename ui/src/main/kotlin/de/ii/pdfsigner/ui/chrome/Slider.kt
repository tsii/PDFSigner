package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import kotlin.math.roundToInt

/**
 * Slider of the masters (brief §Component forms): 8 dp track with 4 dp ends,
 * active part `primary`, inactive part `surfaceContainerHighest`, 20 dp `primary`
 * thumb centred on the active track's end; the thumb centre maps linearly across
 * the full track (S02 page 3 of 12 → cx 147 = 88 + 3/12·236; S03 3.0 pt → cx 142 =
 * 24 + 1/2·236). The stock M3 slider insets the thumb by its radius and draws a
 * 16 dp wavy track, hence this exact form.
 *
 * Height is the thumb diameter (20 dp) at minimum — a caller may pass a taller box (the
 * FR-16 dock slider fills its 48 dp row for the touch target, A1; the track and thumb stay
 * centred on the box's centre line) — and drawing is not clipped so the thumb may overhang
 * the track ends by its radius, as in the masters.
 */
@Composable
fun PdfSignerSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var widthPx by remember { mutableFloatStateOf(0f) }

    fun valueFor(x: Float): Float {
        if (widthPx <= 0f) return value
        val fraction = (x / widthPx).coerceIn(0f, 1f)
        return valueRange.start + (valueRange.endInclusive - valueRange.start) * fraction
    }

    val fraction = if (valueRange.endInclusive > valueRange.start) {
        ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val trackHeight = PdfSignerDimensions.SliderTrackHeight
    val thumbRadius = PdfSignerDimensions.SliderThumbRadius

    Box(
        modifier = modifier
            .heightIn(min = thumbRadius * 2)
            .progressSemantics(value, valueRange)
            .semantics {
                setProgress { v ->
                    onValueChange(v)
                    true
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    onValueChange(valueFor(offset.x))
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragEnd = { onValueChangeFinished?.invoke() },
                    onDragCancel = { onValueChangeFinished?.invoke() },
                ) { change, _ ->
                    change.consume()
                    onValueChange(valueFor(change.position.x))
                }
            }
            .onSizeChanged { widthPx = it.width.toFloat() }
            .drawBehind {
                val trackTop = (size.height - trackHeight.toPx()) / 2f
                val corner = CornerRadius(trackHeight.toPx() / 2f)
                val activeWidth = fraction * size.width
                drawRoundRect(
                    color = colors.surfaceContainerHighest,
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeight.toPx()),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(0f, trackTop),
                    size = Size(activeWidth, trackHeight.toPx()),
                    cornerRadius = corner,
                )
                drawCircle(
                    color = colors.primary,
                    radius = thumbRadius.toPx(),
                    center = Offset(activeWidth, size.height / 2f),
                )
            },
    )
}

/** Nearest integer of [v] inside this range (pager: snap a drag to a page). */
fun ClosedFloatingPointRange<Float>.snapToInt(v: Float): Int =
    v.roundToInt().coerceIn(start.roundToInt(), endInclusive.roundToInt())
