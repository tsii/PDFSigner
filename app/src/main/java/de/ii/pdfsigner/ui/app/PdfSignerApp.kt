package de.ii.pdfsigner.ui.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.ii.pdfsigner.R
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.ui.screens.FieldEditor
import de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame
import de.ii.pdfsigner.ui.screens.DocumentSurfaceScreen
import de.ii.pdfsigner.ui.screens.ExportShareScreen
import de.ii.pdfsigner.ui.screens.FieldEditorsScreen
import de.ii.pdfsigner.ui.screens.FreeTextScreen
import de.ii.pdfsigner.ui.screens.OpenEmptyScreen
import de.ii.pdfsigner.ui.screens.PenSheetScreen
import de.ii.pdfsigner.ui.screens.SignatureCaptureScreen
import de.ii.pdfsigner.ui.screens.SignaturePlacementScreen
import de.ii.pdfsigner.ui.theme.PdfSignerTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * The app root (T13 wiring): consumes the ACCEPTED :ui chrome (T13a, M3) with REAL
 * state from the [AppGraph]. The screen masters stay the design standard: every
 * chrome element comes from the accepted :ui composables; only real data flows in
 * through their parameters.
 *
 * Modes (Phase B): S02 browse + pen-armed, S03 pen sheet, S04 signature capture,
 * S04b placement, S05 field editors, S06 free text; S07 export/share joins with
 * Phase D. One input regime at a time (the graph's penActive discipline).
 */
@Composable
fun PdfSignerApp(graph: AppGraph) {
    PdfSignerTheme {
        val picker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> uri?.let(graph::openDocument) }
        val openPdf = { picker.launch(arrayOf("application/pdf")) }

        // Back exits the active mode (sheet/placement/dialog) back to the surface.
        if (graph.mode != AppMode.Browse || graph.selectedTool != null) {
            BackHandler { graph.exitToBrowse() }
        }

        when (graph.openState) {
            OpenState.Empty -> OpenEmptyScreen(onOpenPdf = openPdf)

            OpenState.Loading -> Box(Modifier.fillMaxSize()) {
                OpenEmptyScreen(onOpenPdf = {})
                LoadingOverlay()
            }

            is OpenState.Failed -> Box(Modifier.fillMaxSize()) {
                OpenEmptyScreen(onOpenPdf = openPdf)
                OpenErrorDialog(
                    reason = (graph.openState as OpenState.Failed).reason,
                    onDismiss = graph::dismissError,
                )
            }

            OpenState.Opened -> OpenedHost(graph, openPdf)
        }

        // T13-R1 (review P2-2): the UnreadableVersion notice surfaces at the APP ROOT —
        // a cold start over a newer-schema session shows the dialog over S01 (and over
        // any other open state/mode), not only inside the S07 export host. Refuse holds
        // (bytes untouched); inform holds at the point of refusal — right at launch,
        // per the masters' dialog idiom (same AlertDialog shape as the open errors).
        SessionNoticeDialog(graph)
    }
}

@Composable
private fun OpenedHost(graph: AppGraph, openPdf: () -> Unit) {
    when (graph.mode) {
        AppMode.PenSheet -> PenSheetHost(graph, openPdf)
        AppMode.PenArmed -> SurfaceHostScreen(graph, openPdf)
        AppMode.SignCapture -> SignCaptureHost(graph, openPdf)
        AppMode.SignPlace -> SignPlaceHost(graph, openPdf)
        AppMode.FieldEditor -> FieldEditorHost(graph, openPdf)
        AppMode.FreeText -> FreeTextHost(graph, openPdf)
        AppMode.ExportShare -> ExportShareHost(graph, openPdf)
        AppMode.Browse -> SurfaceHostScreen(graph, openPdf)
    }
}

// ------------------------------------------------------------------ S07 (export/share)

@Composable
private fun ExportShareHost(graph: AppGraph, openPdf: () -> Unit) {
    // Share sheet; when it returns the staged copy is cleaned up (OW-73).
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { graph.onShareCompleted() }
    // SAF destination picker (first save of this document; OW-77 target persists after).
    val savePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> graph.onSaveTargetPicked(uri) { payload -> launchShare(graph, payload, shareLauncher) } }

    ExportShareScreen(
        onCancel = graph::exitToBrowse,
        onShare = {
            graph.exportForShare { payload ->
                if (graph.pendingExport != null) {
                    savePicker.launch(payload.suggestedFileName)
                } else {
                    launchShare(graph, payload, shareLauncher)
                }
            }
        },
        onBack = graph::exitToBrowse,
        onOpenPdf = openPdf,
        onExportShare = {},
        onModeChange = graph::onExportModeChange,
        onExportFileNameChange = { graph.exportFileName = it },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        mode = graph.exportModeUi,
        exportFileName = graph.exportFileName,
        onDismissRequest = graph::exitToBrowse,
        pageContent = { SurfaceHost(graph) },
    )

    if (graph.exportWarnings.isNotEmpty()) ExportWarningsDialog(graph)
}

/** Launches the system share sheet (T10 ShareSender); OW-73 cleanup runs on return. */
private fun launchShare(
    graph: AppGraph,
    payload: de.ii.pdfsigner.saveshare.SaveSharePayload,
    launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>,
) {
    val intent = graph.shareIntentFor(payload) ?: return
    launcher.launch(android.content.Intent.createChooser(intent, payload.suggestedFileName))
}

/** Warnings from the export (ExportResult incl. OW-38 ValueNotBaked) surfaced per S07. */
@Composable
private fun ExportWarningsDialog(graph: AppGraph) {
    AlertDialog(
        onDismissRequest = graph::dismissExportWarnings,
        title = { Text(stringResource(R.string.export_warnings_title)) },
        text = {
            Column {
                graph.exportWarnings.forEach { warning ->
                    Text(
                        text = when {
                            warning.startsWith("value_not_baked:") ->
                                stringResource(R.string.export_warning_value_not_baked, warning.removePrefix("value_not_baked:"))
                            warning.startsWith("font_family_fallback:") ->
                                stringResource(R.string.export_warning_font_fallback, warning.removePrefix("font_family_fallback:"))
                            else -> warning
                        },
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = graph::dismissExportWarnings) {
                Text(stringResource(R.string.open_error_dismiss))
            }
        },
    )
}

/**
 * UnreadableVersion UX (Phase C): refuse + inform, never wipe. Composed at the app
 * root (T13-R1, review P2-2) — the notice is visible from launch (over S01), not
 * only while the S07 export host is open.
 */
@Composable
private fun SessionNoticeDialog(graph: AppGraph) {
    val notice = graph.sessionNotice ?: return
    AlertDialog(
        onDismissRequest = graph::dismissSessionNotice,
        title = { Text(stringResource(R.string.session_notice_title)) },
        text = {
            Text(
                if (notice.startsWith("app_session_newer_version:")) {
                    stringResource(R.string.session_notice_newer_version, notice.removePrefix("app_session_newer_version:"))
                } else {
                    notice
                },
            )
        },
        confirmButton = {
            TextButton(onClick = graph::dismissSessionNotice) {
                Text(stringResource(R.string.open_error_dismiss))
            }
        },
    )
}

// ------------------------------------------------------------------ S02 (browse + pen armed)

@Composable
private fun SurfaceHostScreen(graph: AppGraph, openPdf: () -> Unit) {
    var showAbout by remember { mutableStateOf(false) }
    DocumentSurfaceScreen(
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        onAbout = { showAbout = true },
        fileName = graph.fileName,
        page = graph.page + 1, // the chrome reports 1-based pages (S02: 3 of 12)
        pageCount = graph.pageCount,
        onPageChange = graph::jumpToPage,
        selectedTool = graph.selectedTool,
        onToolSelect = graph::onToolSelect,
        pageContent = {
            // The real surface — one view, one transform — with the real-state overlay.
            SurfaceHost(graph)
            DocumentStateOverlay(graph)
        },
    )
    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
}

/** The real document surface embedded into the S02/S03/S04b/S06 page window. */
@Composable
private fun SurfaceHost(graph: AppGraph) {
    AndroidView(
        factory = { graph.surface },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * The real-state overlay over the surface (Phase E: "no placeholder data left"):
 * filled form field widgets (per their real widget rects), free-text items at their
 * anchors, placed signatures at their placements — all positioned through the ONE
 * surface transform (screen px → dp within this box), recomposed on every scroll/zoom
 * change ([AppGraph.surfaceFrame]).
 */
@Composable
private fun DocumentStateOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    // Consume the frame counter so pan/zoom recomposes the overlay positions.
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val transform = graph.surface.surfaceTransform ?: return

    Box(Modifier.fillMaxSize()) {
        // Filled field widgets (values only — the page tiles show the empty forms).
        graph.fields.forEach { field ->
            val value = graph.fieldValues[field.qualifiedName] ?: return@forEach
            field.widgets.forEach { widget ->
                val (x, y) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
                val (_, bottom) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.bottom))
                val (_, right) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.right, widget.rect.top))
                val wDp = abs(right - x) / density.density
                val hDp = abs(y - bottom) / density.density
                val text = when (value) {
                    is FieldValue.Text -> value.text
                    is FieldValue.Checkbox -> if (value.checked) "✓" else ""
                    is FieldValue.Radio -> value.onValue
                    is FieldValue.Dropdown -> value.option
                }
                FieldValueBox(
                    text = text,
                    checked = (value as? FieldValue.Checkbox)?.checked == true,
                    offsetDp = Offset(x / density.density, minOf(y, bottom) / density.density),
                    widthDp = max(wDp, 8f),
                    heightDp = max(hDp, 8f),
                )
            }
        }

        // Free-text items at their anchors (left edge of the first line's baseline).
        // The SELECTED item is skipped while S06 is open — the frame overlay renders
        // it (and carries it through the live drag preview); no duplicate under the
        // frame box, no stale text at the old anchor mid-drag.
        graph.freeTexts.forEach { placement ->
            if (graph.mode == AppMode.FreeText && placement === graph.selectedFreeText) return@forEach
            val item = placement.item
            val (_, topY) = transform.userToScreen(item.page, PdfPoint(item.position.x, item.position.y + item.fontSizePt))
            val (anchorX, anchorY) = transform.userToScreen(item.page, item.position)
            Text(
                text = item.text,
                fontSize = with(density) { (item.fontSizePt * transform.scale / density.density).coerceAtLeast(1f).toSp() },
                color = Color.Black,
                modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(anchorX.toInt(), topY.toInt()) },
            )
        }

        // Placed signatures (committed ones in browse; the active one in S04b).
        val active = graph.activePlacement
        val signature = graph.savedSignature
        val drawn = buildList {
            addAll(graph.signaturePlacements)
            if (active != null && graph.mode == AppMode.SignPlace) add(active)
        }
        drawn.forEach { placement ->
            PlacedSignatureInk(graph, placement, signature, transform, density.density)
        }
    }
}

/** A filled field widget visual (the masters' primaryContainer/primary style). */
@Composable
private fun BoxScope.FieldValueBox(
    text: String,
    checked: Boolean,
    offsetDp: Offset,
    widthDp: Float,
    heightDp: Float,
) {
    val colors = MaterialTheme.colorScheme
    if (checked) {
        Canvas(
            Modifier
                .offset(offsetDp.x.dp, offsetDp.y.dp)
                .size(max(widthDp, 18f).dp, max(heightDp, 18f).dp),
        ) {
            val radius = 2.dp.toPx()
                drawRoundRect(colors.primary, cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius))
                val check = androidx.compose.ui.graphics.Path().apply {
                    moveTo(4.dp.toPx(), 9.dp.toPx())
                    lineTo(8.dp.toPx(), 13.dp.toPx())
                    lineTo(15.dp.toPx(), 4.dp.toPx())
                }
                drawPath(check, colors.onPrimary, style = Stroke(2.5.dp.toPx()))
        }
    } else if (text.isNotEmpty()) {
        Box(
            Modifier
                .offset(offsetDp.x.dp, offsetDp.y.dp)
                .size(widthDp.dp, heightDp.dp)
                .clip(RoundedCornerShape(4.dp))
                .padding(0.dp),
        ) {
            Text(
                text = text,
                fontSize = 14.sp,
                color = colors.onPrimaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp, end = 4.dp),
            )
        }
    }
}

/** Placed signature ink drawn through the single transform (centreline with widths). */
@Composable
private fun BoxScope.PlacedSignatureInk(
    graph: AppGraph,
    placement: SignaturePlacement,
    signature: de.ii.pdfsigner.ui.document.signature.SavedSignature?,
    transform: de.ii.pdfsigner.ui.document.surface.SurfaceTransform,
    density: Float,
) {
    val sig = signature ?: return
    val strokes = de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes(sig, placement)
    val ink = Color(AppGraph.SAVED_SIGNATURE_INK)
    Canvas(Modifier.fillMaxSize()) {
        strokes.forEach { stroke ->
            val points = stroke.points
            if (points.size < 2) return@forEach
            for (i in 0 until points.size - 1) {
                val a = points[i]
                val b = points[i + 1]
                val (ax, ay) = transform.userToScreen(stroke.page, PdfPoint(a.x, a.y))
                val (bx, by) = transform.userToScreen(stroke.page, PdfPoint(b.x, b.y))
                val width = ((a.width + b.width) / 2f * transform.scale / density).coerceAtLeast(0.5f)
                drawLine(
                    ink,
                    Offset(ax, ay),
                    Offset(bx, by),
                    strokeWidth = width.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ S03 (pen sheet)

@Composable
private fun PenSheetHost(graph: AppGraph, openPdf: () -> Unit) {
    PenSheetScreen(
        onCancel = graph::exitToBrowse,
        onDone = { graph.enterMode(AppMode.PenArmed) },
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        onBack = graph::exitToBrowse,
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        selectedColour = graph.penColour,
        onColourSelect = graph::onPenColourSelect,
        thicknessPt = graph.penThicknessPt,
        onThicknessChange = graph::onPenThicknessChange,
        onDismissRequest = graph::exitToBrowse,
        pageContent = { SurfaceHost(graph) },
        velocityInkPolygon = graph.penVelocityPreviewPolygon(),
    )
}

// ------------------------------------------------------------------ S04 (signature capture)

@Composable
private fun SignCaptureHost(graph: AppGraph, openPdf: () -> Unit) {
    SignatureCaptureScreen(
        onClear = graph::clearCapture,
        onPlaceOnPage = graph::placeCapturedSignature,
        onBack = graph::exitToBrowse,
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        placeEnabled = graph.captureHasInk,
        pageContent = { SurfaceHost(graph) },
        captureContent = {
            AndroidView(
                factory = { graph.captureSurface },
                modifier = Modifier.fillMaxSize(),
            )
        },
    )
}

// ------------------------------------------------------------------ S04b (placement)

@Composable
private fun SignPlaceHost(graph: AppGraph, openPdf: () -> Unit) {
    SignaturePlacementScreen(
        onDelete = graph::deleteActivePlacement,
        onDone = graph::finalizePlacement,
        onBack = graph::exitToBrowse,
        onShare = { graph.enterMode(AppMode.ExportShare) },
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        pageContent = {
            SurfaceHost(graph)
            DocumentStateOverlay(graph)
        },
        placementOverlay = { PlacementFrameOverlay(graph) },
    )
}

/** The active placement's dashed frame + handles at its REAL bounds (S04b master). */
@Composable
private fun BoxScope.PlacementFrameOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val transform = graph.surface.surfaceTransform ?: return
    val placement = graph.activePlacement ?: return
    val signature = graph.savedSignature ?: return
    val bounds = de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedBounds(signature, placement)

    val tl = transform.userToScreen(placement.page, PdfPoint(bounds.left, bounds.top))
    val br = transform.userToScreen(placement.page, PdfPoint(bounds.right, bounds.bottom))
    val x = minOf(tl.first, br.first) / density.density
    val y = minOf(tl.second, br.second) / density.density
    val w = abs(br.first - tl.first) / density.density
    val h = abs(tl.second - br.second) / density.density
    if (w <= 0f || h <= 0f) return

    Box(Modifier.offset(x.dp, y.dp).size(w.dp, h.dp)) {
        SignaturePlacementFrame(Modifier.fillMaxSize())
    }
}

// ------------------------------------------------------------------ S05 (field editors)

@Composable
private fun FieldEditorHost(graph: AppGraph, openPdf: () -> Unit) {
    val field = graph.editingField
    if (field == null) {
        SurfaceHostScreen(graph, openPdf)
        return
    }
    FieldEditorsScreen(
        onDone = graph::commitFieldEditor,
        onBack = graph::exitToBrowse,
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        imeVisible = false,
        onDismissRequest = graph::commitFieldEditor,
        editors = fieldEditors(graph, field),
        pageContent = { SurfaceHost(graph) },
    )
}

/** Maps the tapped [de.ii.pdfsigner.forms.FormField] onto the S05 editors it needs. */
@Composable
private fun fieldEditors(graph: AppGraph, field: de.ii.pdfsigner.forms.FormField): List<FieldEditor> {
    val label = field.qualifiedName.substringAfterLast('.')
    return when (field.type) {
        de.ii.pdfsigner.forms.FormFieldType.TEXT -> listOf(
            FieldEditor.Text(
                label = label,
                value = graph.editingText,
                onValueChange = { graph.editingText = it },
                focused = true,
            ),
        )
        de.ii.pdfsigner.forms.FormFieldType.DROPDOWN -> listOf(
            FieldEditor.Dropdown(
                label = label,
                value = (graph.fieldValues[field.qualifiedName] as? FieldValue.Dropdown)?.option ?: "",
                options = field.options,
                onOptionSelect = { graph.applyFieldFill(field.qualifiedName, FieldValue.Dropdown(it)) },
            ),
        )
        de.ii.pdfsigner.forms.FormFieldType.RADIO -> listOf(
            FieldEditor.Radio(
                label = label,
                options = field.options,
                selected = (graph.fieldValues[field.qualifiedName] as? FieldValue.Radio)?.onValue,
                onOptionSelect = { graph.applyFieldFill(field.qualifiedName, FieldValue.Radio(it)) },
            ),
        )
        else -> emptyList()
    }
}

// ------------------------------------------------------------------ S06 (free text)

@Composable
private fun FreeTextHost(graph: AppGraph, openPdf: () -> Unit) {
    val selected = graph.selectedFreeText
    if (selected == null) {
        SurfaceHostScreen(graph, openPdf)
        return
    }
    val item = selected.item
    FreeTextScreen(
        onDone = graph::commitFreeText,
        onBack = graph::exitToBrowse,
        onShare = { graph.enterMode(AppMode.ExportShare) },
        onOpenPdf = openPdf,
        onExportShare = { graph.enterMode(AppMode.ExportShare) },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        text = item.text,
        onTextChange = graph::editSelectedFreeText,
        sizePt = selected.effectiveSizePt.toInt(),
        onSizeChange = graph::resizeSelectedFreeText,
        // The scrim stays VISUAL-ONLY in S06 (onDismissRequest = null): the page hosts
        // the "drag to move" affordance — a page touch is a drag candidate on the
        // selected item's frame, never a sheet dismissal (S06 master idiom; a tap is
        // a zero-delta drag and does nothing). Done and Back dismiss the sheet.
        onDismissRequest = null,
        pageContent = {
            SurfaceHost(graph)
            DocumentStateOverlay(graph)
        },
        itemOverlay = { FreeTextFrameOverlay(graph) },
    )
}

/** The selected free-text item's frame at its REAL anchor (S06 master). */
@Composable
private fun BoxScope.FreeTextFrameOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val transform = graph.surface.surfaceTransform ?: return
    val selected = graph.selectedFreeText ?: return
    val item = selected.item

    // Anchor = left edge of the first line's baseline → top-left of the frame sits
    // one line-height above it. Visual only (the engine owns placement truth).
    // While a drag runs, the LIVE preview (screen-space offset only — no conversion,
    // no engine call mid-drag, FTMOVE §7) carries the frame with the finger; the
    // engine move happens once, at release.
    val preview = graph.freeTextDragPreview ?: Offset.Zero
    val (x, baselineY) = transform.userToScreen(item.page, PdfPoint(item.position.x, item.position.y))
    val linePx = item.fontSizePt * transform.scale
    val xDp = (x + preview.x) / density.density
    val yDp = (baselineY + preview.y - linePx) / density.density
    val wDp = (item.text.length * item.fontSizePt * 0.55f * transform.scale + 16f).coerceAtLeast(24f) / density.density
    val hDp = (linePx * 1.9f).coerceAtLeast(20f) / density.density

    Box(Modifier.offset(xDp.dp, yDp.dp).size(wDp.dp, hDp.dp)) {
        de.ii.pdfsigner.ui.chrome.FreeTextItemFrame(
            text = item.text,
            sizePt = item.fontSizePt.toInt(),
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// ------------------------------------------------------------------ shared chrome pieces

/** The masters' loading state: a centred spinner + caption while the open runs off-main (OW-46). */
@Composable
private fun LoadingOverlay() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.opening_document))
        }
    }
}

/** Error dialog for a failed open (corrupt/missing file) — refuse + inform, never fake success. */
@Composable
private fun OpenErrorDialog(reason: OpenState.Failed.Reason, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.open_error_title)) },
        text = {
            Text(
                stringResource(
                    when (reason) {
                        OpenState.Failed.Reason.Missing -> R.string.open_error_missing
                        OpenState.Failed.Reason.Corrupt -> R.string.open_error_corrupt
                    },
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.open_error_dismiss)) }
        },
    )
}

/** Overflow "About" — the masters' third menu item. */
@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = { Text(stringResource(R.string.about_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.open_error_dismiss)) }
        },
    )
}
