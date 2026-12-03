package de.ii.pdfsigner.ui.placeholder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.PdfSignerTheme
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.tiny
import de.ii.pdfsigner.ui.theme.hint
import de.ii.pdfsigner.ui.theme.fieldText

/**
 * Matching-state sample data of the masters (DESIGN_COMPARISON_BRIEF §Matching-state
 * definitions). Data, not UI text: the real values come from the opened document.
 */
object SampleData {
    const val ContractPdf = "contract.pdf"
    const val FormPdf = "form.pdf"
    const val NotesPdf = "notes.pdf"
    const val SignedPdf = "contract-signed.pdf"
    const val JaneAppleseed = "Jane Appleseed"
    const val Apt5 = "Apt 5"
    const val Germany = "Germany"
    const val Home = "Home"
    const val Work = "Work"
    const val ReceivedThanks = "Received, thanks!"
    const val SamplePage = 3
    const val SamplePageCount = 12
    const val SampleThicknessPt = 3.0f
    const val SampleTextSizePt = 18
}

/**
 * ACC3 F11: the masters annotate the page frame with the "PDF page" label — a spec
 * annotation of the same class as "System IME — reference only". Preview/matching
 * renders keep it (default `true`); the wired app provides `false` so the annotation
 * never lands on the user's document.
 */
val LocalPageAnnotationVisible = staticCompositionLocalOf { true }

/**
 * PDF page frame of the pre-FR-16 masters (x 36, y 140, 340×480, rx 4, `page` fill, 1 dp
 * `outlineVariant`) with the "PDF page" label on its top edge and three text-line
 * placeholder bars. Still the landscape window frame (DR-11: [width]/[height] take the accepted
 * landscape masters' window sizes — S02: 620×268 at (24,104); S03/S04b: 520×268). The portrait
 * document screens use [FullWidthPlaceholderPage] since FR-16. Page content is a placeholder:
 * page-relative offsets match the masters (field at (24, 160) on S05; frames at (54, 160) on
 * S04b/S06).
 */
@Composable
fun PlaceholderPage(
    modifier: Modifier = Modifier,
    width: Dp = PdfSignerDimensions.PageWidth,
    height: Dp = PdfSignerDimensions.PageHeight,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.size(width, height)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(PdfSignerTheme.palette.page, PdfSignerShape.page)
                .border(1.dp, colors.outlineVariant, PdfSignerShape.page),
        ) {
            Column(Modifier.padding(PdfSignerDimensions.PagePlaceholderInset)) {
                PlaceholderLine(292.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(260.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(276.dp)
            }
            content()
        }
        if (LocalPageAnnotationVisible.current) {
            Text(
                text = stringResource(R.string.ps_placeholder_page),
                style = MaterialTheme.typography.tiny,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-10).dp), // baseline on the frame's top edge (S02 <text x='206' y='140'>)
            )
        }
    }
}

@Composable
private fun PlaceholderLine(width: Dp) {
    Box(Modifier.size(width, 8.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)))
}

/** S02 page content (FR-16 full-width master): the filled "Jane Appleseed" chip at page (48, 264)
 * 218×44 and the checked checkbox at (48, 337) (`<rect x='48' y='352'>` / `<rect x='48' y='425'>`
 * − page origin (0, 88)). */
@Composable
fun SampleDocumentPageContent() {
    PlaceholderField(
        text = SampleData.JaneAppleseed,
        modifier = Modifier
            .offset(48.dp, 264.dp)
            .size(218.dp, 44.dp),
    )
    PlaceholderCheckbox(Modifier.offset(48.dp, 337.dp))
}

/**
 * FR-16 full-bleed page window (DESIGN_FR16 §4.2; frozen masters S02_fullwidth). Fills its
 * parent — the scaffold's page window, 412×628 on the master frame (viewport y 80–716 minus the
 * 8 dp breathing gap the scaffold draws above it): a 2 dp drop shadow under the page card, the
 * page card full width × 582 (rx 0, `page` fill, 1 dp `outlineVariant` — separation comes from
 * the outline + shadow, not from margins), the master's text-line bars at x 24 (8 dp annotation
 * keep-out + 16 dp page padding), [content], and the 46 dp next-page peep (master: 38 dp of the
 * following page at page y 590, 40 % opacity, one text bar). Clipped to the window so a shorter
 * window never leaks card art into the dock.
 */
@Composable
fun FullWidthPlaceholderPage(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val palette = PdfSignerTheme.palette
    Box(modifier.fillMaxSize().clipToBounds()) {
        // Master <rect x='0' y='90' width='412' height='582' fill='#000000' opacity='0.18'>.
        Box(
            Modifier
                .fillMaxWidth()
                .height(FullWidthDimensions.PageHeight)
                .offset(y = FullWidthDimensions.PageShadowOffset)
                .background(Color.Black.copy(alpha = palette.pageShadowAlpha)),
        )
        // Master <rect x='0' y='88' width='412' height='582' fill='#FFFFFF' stroke='#CAC4D0'>.
        Box(
            Modifier
                .fillMaxWidth()
                .height(FullWidthDimensions.PageHeight)
                .background(palette.page)
                .border(FullWidthDimensions.PageOutline, colors.outlineVariant),
        ) {
            Column(Modifier.offset(x = FullWidthDimensions.PagePlaceholderInset)) {
                Spacer(Modifier.height(29.dp)) // <rect x='24' y='117'> − page 88
                PlaceholderLine(354.dp)
                Spacer(Modifier.height(11.dp))
                PlaceholderLine(315.dp)
                Spacer(Modifier.height(12.dp))
                PlaceholderLine(334.dp)
                Spacer(Modifier.height(306.dp)) // <rect x='24' y='470'>
                PlaceholderLine(354.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(315.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(334.dp)
                Spacer(Modifier.height(70.dp)) // <rect x='24' y='580'>
                PlaceholderLine(354.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(280.dp)
                Spacer(Modifier.height(8.dp))
                PlaceholderLine(320.dp)
            }
            content()
        }
        // Master <g opacity='0.4'><rect x='0' y='678' width='412' height='38'> … </g> (the peep).
        Box(
            Modifier
                .fillMaxWidth()
                .height(FullWidthDimensions.PeekHeight)
                .offset(y = FullWidthDimensions.PeekTop)
                .alpha(FullWidthDimensions.PeekAlpha)
                .background(palette.page)
                .border(FullWidthDimensions.PageOutline, colors.outlineVariant),
        ) {
            Box(
                Modifier
                    .padding(start = FullWidthDimensions.PagePlaceholderInset)
                    .offset(y = 10.dp), // <rect x='24' y='688'>
            ) {
                PlaceholderLine(300.dp)
            }
        }
    }
}

/** S05 page content: the "Apt 5" field being edited. */
@Composable
fun SampleFormPageContent() {
    PlaceholderField(
        text = SampleData.Apt5,
        modifier = Modifier
            .offset(24.dp, 160.dp) // S05 <rect x='60' y='300'> − page (36, 140)
            .size(200.dp, 36.dp),
    )
}

/** Filled form field as the masters draw it: primaryContainer, 2 dp primary stroke, rx 4, 14 sp onPrimaryContainer at x +10. */
@Composable
fun PlaceholderField(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(MaterialTheme.colorScheme.primaryContainer, PdfSignerShape.textField)
            .border(2.dp, MaterialTheme.colorScheme.primary, PdfSignerShape.textField),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.body,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp),
        )
    }
}

/** Checked checkbox: 18 dp, r 2, primary, 2.5 dp onPrimary check (S02 <path d='M74 369 l4 4 l7 -9'>). */
@Composable
fun PlaceholderCheckbox(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.size(PdfSignerDimensions.CheckboxSize)) {
        val radius = 2.dp.toPx()
        drawRoundRect(colors.primary, cornerRadius = CornerRadius(radius, radius))
        val check = Path().apply {
            moveTo(4.dp.toPx(), 9.dp.toPx())
            lineTo(8.dp.toPx(), 13.dp.toPx())
            lineTo(15.dp.toPx(), 4.dp.toPx())
        }
        drawPath(check, colors.onPrimary, style = Stroke(2.5.dp.toPx()))
    }
}

/**
 * Signature capture box of S04: 364×180, `page` fill, dotted `primary` 2 dp (8/6),
 * rx 12. [content] hosts the ink surface — here a sample stroke.
 *
 * ACC3 F4 layering choice (binding, documented): the production capture surface is
 * an OPAQUE `AndroidView` that covers everything drawn BEHIND content — so the fill
 * stays a background modifier, but the dotted border is drawn in FRONT via
 * `drawWithContent` (content first, border on top). The border is therefore visible
 * over the surface; the fill remains the box's own background for the transparent/
 * placeholder case.
 */
@Composable
fun SignatureCaptureBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = { PlaceholderInkStroke(PlaceholderStroke.Capture) },
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .background(PdfSignerTheme.palette.page, PdfSignerShape.captureBox)
            .drawWithContent {
                drawContent()
                drawDashedBorderInFront(colors.primary, 2.dp, 8.dp, 6.dp, 12.dp)
            },
    ) {
        content()
    }
}

/** The S04 dotted border, drawn ON TOP of the content (see [SignatureCaptureBox]). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDashedBorderInFront(
    colour: Color,
    width: Dp,
    dashOn: Dp,
    dashOff: Dp,
    corner: Dp,
) {
    val w = width.toPx()
    drawRoundRect(
        color = colour,
        topLeft = Offset(w / 2f, w / 2f),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(corner.toPx(), corner.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOn.toPx(), dashOff.toPx()))),
    )
}

/** The two ink strokes the masters draw (page content placeholders for the ink lane). */
enum class PlaceholderStroke { Capture, Placed }

/** Blue-ink sample stroke from the masters, scaled to the box it is drawn in. */
@Composable
fun PlaceholderInkStroke(stroke: PlaceholderStroke, modifier: Modifier = Modifier) {
    val ink: Color = PdfSignerTheme.palette.ink
    Canvas(modifier.fillMaxSize()) {
        val sx: Float
        val sy: Float
        val width: Float
        val path = Path()
        when (stroke) {
            // S04 <path d='M70 470 C 100 400, 120 400, 130 470 S 170 520, 200 450 C 220 410, 250 440, 280 465 S 330 480, 350 440'>, 3.5 dp, box 364×180
            PlaceholderStroke.Capture -> {
                sx = size.width / 364f
                sy = size.height / 180f
                width = 3.5.dp.toPx()
                path.moveTo(46f * sx, 106f * sy)
                path.cubicTo(76f * sx, 36f * sy, 96f * sx, 36f * sy, 106f * sx, 106f * sy)
                path.cubicTo(116f * sx, 176f * sy, 146f * sx, 156f * sy, 176f * sx, 86f * sy) // SVG 'S': reflection of (96, 36) about (106, 106)
                path.cubicTo(196f * sx, 46f * sy, 226f * sx, 76f * sy, 256f * sx, 101f * sy)
                path.cubicTo(286f * sx, 126f * sy, 306f * sx, 116f * sy, 326f * sx, 76f * sy) // SVG 'S': reflection of (226, 76) about (256, 101)
            }
            // S04b <path d='M120 348 C 140 318, 150 318, 155 348 S 180 368, 200 343 C 215 328, 230 338, 260 348'>, 2.5 dp, frame 200×80
            PlaceholderStroke.Placed -> {
                sx = size.width / 200f
                sy = size.height / 80f
                width = 2.5.dp.toPx()
                path.moveTo(30f * sx, 48f * sy)
                path.cubicTo(50f * sx, 18f * sy, 60f * sx, 18f * sy, 65f * sx, 48f * sy)
                path.cubicTo(70f * sx, 78f * sy, 90f * sx, 68f * sy, 110f * sx, 43f * sy) // SVG 'S': reflection of (60, 18) about (65, 48)
                path.cubicTo(125f * sx, 28f * sy, 140f * sx, 38f * sy, 170f * sx, 48f * sy)
            }
        }
        drawPath(path, ink, style = Stroke(width, cap = StrokeCap.Round))
    }
}

private fun Modifier.drawDashed(colour: Color, width: Dp, dashOn: Dp, dashOff: Dp, corner: Dp): Modifier =
    this.drawBehind {
        val w = width.toPx()
        drawRoundRect(
            color = colour,
            topLeft = Offset(w / 2f, w / 2f),
            size = Size(size.width - w, size.height - w),
            cornerRadius = CornerRadius(corner.toPx(), corner.toPx()),
            style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashOn.toPx(), dashOff.toPx()))),
        )
    }

/**
 * System IME area as the S05 master labels it ("reference only", y 776–916): a
 * stand-in for matching-state renders; production uses `imePadding` with the real IME.
 */
@Composable
fun ImePlaceholder(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .height(PdfSignerDimensions.MasterImeHeight)
            .background(colors.surfaceContainerHighest),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.ps_placeholder_ime), style = MaterialTheme.typography.hint, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        listOf("q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m  Done").forEach { row ->
            Text(row, style = MaterialTheme.typography.fieldText, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
        }
    }
}
