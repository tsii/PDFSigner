package de.ii.pdfsigner.ui.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import de.ii.pdfsigner.ui.chrome.FreeTextPreviewFrame
import de.ii.pdfsigner.ui.screens.StepperPill
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.ii.pdfsigner.R
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.chrome.PdfSignerSheet
import de.ii.pdfsigner.ui.chrome.PdfSignerTextField
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import de.ii.pdfsigner.ui.screens.FieldEditorSheetHeight
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.sheetTitle
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.screens.FreeTextSizeRange
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.screens.FieldNavRow
import de.ii.pdfsigner.ui.screens.FieldStep
import de.ii.pdfsigner.ui.screens.fieldReadingOrder
import de.ii.pdfsigner.ui.screens.DocumentSurfaceScreen
import de.ii.pdfsigner.ui.screens.ExportShareScreen
import de.ii.pdfsigner.ui.screens.FreeTextScreen
import de.ii.pdfsigner.ui.screens.OpenEmptyScreen
import de.ii.pdfsigner.ui.screens.PenSheetScreen
import de.ii.pdfsigner.ui.document.signature.PlacementHandleRescale
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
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
 *
 * ACC3 F11: the "PDF page" label is a master spec annotation (the same class as
 * "System IME — reference only") — production never draws it on the user's
 * document ([LocalPageAnnotationVisible] provided false here).
 */
@Composable
fun PdfSignerApp(graph: AppGraph) {
    PdfSignerTheme {
        // DR-1: ONE picker contract behind BOTH launch sites — the S01 pill and the
        // top-bar overflow item construct EQUIVALENT intents (the entry label documents
        // the site; the platform-documented idiom: CATEGORY_OPENABLE + application/pdf —
        // see OpenPdfPickerContract).
        val picker = rememberLauncherForActivityResult(
            OpenPdfDocumentContract(),
        ) { uri -> uri?.let(graph::openDocument) }
        val openPdfFromS01 = { picker.launch(OpenPdfEntry.S01_PILL) }
        val openPdfFromOverflow = { picker.launch(OpenPdfEntry.TOP_BAR_OVERFLOW) }

        // DR-12: the masters' back idiom — ONE source for the system BackHandler and
        // the top-bar back button: sheet/armed tool → dismiss/clear; document → S01;
        // S01 → the system default (finish). See [AppGraph.backAction].
        graph.backAction()?.let { action -> BackHandler(onBack = action) }

        androidx.compose.runtime.CompositionLocalProvider(
            de.ii.pdfsigner.ui.placeholder.LocalPageAnnotationVisible provides false,
        ) {
            when (graph.openState) {
            OpenState.Empty -> OpenEmptyScreen(onOpenPdf = openPdfFromS01)

            OpenState.Loading -> Box(Modifier.fillMaxSize()) {
                OpenEmptyScreen(onOpenPdf = {})
                LoadingOverlay()
            }

            is OpenState.Failed -> Box(Modifier.fillMaxSize()) {
                OpenEmptyScreen(onOpenPdf = openPdfFromS01)
                OpenErrorDialog(
                    reason = (graph.openState as OpenState.Failed).reason,
                    onDismiss = graph::dismissError,
                )
            }

            OpenState.Opened -> OpenedHost(graph, openPdfFromOverflow)
            }

            // T13-R1 (review P2-2): the UnreadableVersion notice surfaces at the APP ROOT —
            // a cold start over a newer-schema session shows the dialog over S01 (and over
            // any other open state/mode), not only inside the S07 export host. Refuse holds
            // (bytes untouched); inform holds at the point of refusal — right at launch,
            // per the masters' dialog idiom (same AlertDialog shape as the open errors).
            SessionNoticeDialog(graph)
        }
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

    // OW-92 (R-EXPORT): the Save entry's SAF create-document picker — the ONLY launcher
    // that arms [AppGraph.pendingSave] (via exportForSave below). Save NEVER arms a
    // share; the Share button below NEVER arms this picker (DR-8 decoupling).
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(de.ii.pdfsigner.saveshare.ExportNaming.PDF_MIME),
    ) { uri -> graph.onSaveTargetPicked(uri) }

    ExportShareScreen(
        onCancel = graph::exitToBrowse,
        // OW-92: Save saves — export (EDITED name, OW-93), then the SAF picker; the
        // returned Uri writes through the engine's replace-truncation SAF write.
        // NEVER arms a share.
        onSave = {
            graph.exportForSave { payload -> saveLauncher.launch(payload.suggestedFileName) }
        },
        // DR-8 untangling: Share SHARES — export, then the system share sheet
        // (ACTION_SEND + application/pdf + the T10 grant). The share path NEVER
        // detours through a SAF CreateDocument save (the delivered build armed a
        // pending save from THIS button — the reported "Share saves" crossing);
        // the save leg is the Save button's own path above.
        onShare = { shareOut(graph, shareLauncher) },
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

/** Share-out (DR-7/DR-8): export the CURRENT document state, then ACTION_SEND. */
private fun shareOut(
    graph: AppGraph,
    launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>,
) {
    graph.exportForShare { payload -> launchShare(graph, payload, launcher) }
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
                            warning.startsWith("save_failed:") ->
                                // P2 (exec-0e1b0dfb): an unwritable SAF target must
                                // not leave the S07 sheet silent — same dialog state
                                // as the export failures (no new UI pattern).
                                stringResource(R.string.export_warning_save_failed)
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
        // ACC3 N1: the masters' dialog inset is 36 dp (container x 36..376, width 340 —
        // DialogInset). The M3 platform-default dialog width sat at 46..366;
        // usePlatformDefaultWidth=false + the explicit 340 dp container restores the
        // master geometry (M3's built-in 24 dp content inset then matches the masters'
        // DialogContentInset inside it); everything else (scrim, centre placement,
        // text button) stays the accepted idiom.
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.width(340.dp),
        title = {
            Text(stringResource(R.string.session_notice_title))
        },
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
    // DR-7: the top-bar share icon shares the EDITED document straight out —
    // export, then the system share sheet: ACTION_SEND + application/pdf + the
    // FileProvider grant (the proven T10 ShareSender path; OW-73 staging cleanup on
    // return). Dead in the delivered build — the S02 wiring never passed onShare.
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { graph.onShareCompleted() }
    DocumentSurfaceScreen(
        onOpenPdf = openPdf,
        onExportShare = { graph.enterExportShare() },
        onAbout = { showAbout = true },
        // DR-12: document → S01; armed tool → cleared (one source with BackHandler).
        onBack = graph.backAction() ?: {},
        // DR-7: the top-bar share icon shares the edited document (dead in the
        // delivered build — the S02 wiring never passed onShare). No name editor on
        // this entry: the engine's ExportNaming suggestion stays the share name
        // (the S07 sheet edit is cleared on sheet exit; OW-93).
        onShare = { shareOut(graph, shareLauncher) },
        fileName = graph.fileName,
        page = graph.page + 1, // the chrome reports 1-based pages (S02: 3 of 12)
        pageCount = graph.pageCount,
        onPageChange = graph::jumpToPage,
        selectedTool = graph.selectedTool,
        onToolSelect = graph::onToolSelect,
        // FR-16: the fit-relative zoom (dock slider + transient chip) and the transient
        // two-pointer chrome hide (Browse only — the graph gates it per mode, C4).
        zoomPercent = graph.zoomPercent,
        onZoomPercentChange = graph::zoomToPercent,
        chromeHidden = graph.chromeHidden,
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
internal fun DocumentStateOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    // Consume the frame counter so pan/zoom/fit recomposes the overlay positions.
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val transform = graph.surface.surfaceTransform ?: return
    // ACC R2: the transform settles (initial fit) only after the view measured —
    // `setViewport` runs in onSizeChanged. Until then the numbers below are garbage;
    // skip that first frame instead of composing children with stale offsets that
    // never re-evaluate (the fit's afterScrollChanged bumps surfaceFrame → this
    // overlay recomposes and re-derives every number below).
    if (transform.viewportW <= 0f || transform.viewportH <= 0f) return

    Box(Modifier.fillMaxSize()) {
        /*
         * Filled field widgets (ACC4 R1/R2):
         * - TEXT/DROPDOWN: PdfRendererTileSource renders the file AS OPENED AT SESSION
         *   START via the platform PdfRenderer — the in-session pdfbox fills NEVER reach
         *   the tiles, so the page keeps the file's stale baked appearance ("Jane Doe"/
         *   "Germany"). Every COMMITTED value therefore gets an on-page visual in the
         *   masters' idiom: the primaryContainer filled-field box with the 2 dp primary
         *   stroke (master bbox 71–249 × 301–335 dp), drawn OVER the widget rect (the
         *   opaque box covers the stale baked appearance — no visible double-draw).
         *   Export still applies the real pdfbox values; this overlay is what the user
         *   sees while working (the original file itself is never modified — WIP view).
         * - CHECKBOX: the master's check visual over the widget (kept as accepted).
         * - RADIO: the selected option as the master's M3 disc at the SELECTED kid's
         *   rect — option index == widget index; a mismatch falls back to no overlay.
         *
         * ACC R2: every position/size number is DERIVED HERE (in the composition that
         * reads surfaceFrame) and passed as a VALUE — child composables with stable
         * unchanged parameters (the transform instance mutates in place) are skipped by
         * Compose and would otherwise freeze their first, pre-fit offsets at fresh
         * open and cold restore (displaced −47.6/−41 dp, ACC #4 R2).
         */
        graph.fields.forEach { field ->
            val value = graph.fieldValues[field.qualifiedName] ?: return@forEach
            when (value) {
                is FieldValue.Checkbox -> if (value.checked) {
                    field.widgets.forEach { widget ->
                        val (x, top) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
                        val (_, bottom) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.bottom))
                        CheckboxMark(
                            offsetXDp = x / density.density,
                            offsetYDp = minOf(top, bottom) / density.density,
                            sizeDp = max(abs(top - bottom) / density.density, 18f),
                        )
                    }
                }
                is FieldValue.Radio -> {
                    val widget = field.widgets.getOrNull(field.options.indexOf(value.onValue))
                    if (widget != null) {
                        val (x, top) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
                        val (_, bottom) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.bottom))
                        RadioDisc(
                            offsetXDp = x / density.density,
                            offsetYDp = minOf(top, bottom) / density.density,
                            sizeDp = (abs(top - bottom) / density.density).coerceAtLeast(20f),
                        )
                    }
                }
                is FieldValue.Text -> field.widgets.forEach { widget ->
                    val box = committedValueBoxGeometry(transform, widget, density.density)
                    CommittedValueBox(
                        text = value.text,
                        offsetXDp = box.offsetXDp,
                        offsetYDp = box.offsetYDp,
                        widthDp = box.widthDp,
                        heightDp = box.heightDp,
                    )
                }
                is FieldValue.Dropdown -> field.widgets.forEach { widget ->
                    val box = committedValueBoxGeometry(transform, widget, density.density)
                    CommittedValueBox(
                        text = value.option,
                        offsetXDp = box.offsetXDp,
                        offsetYDp = box.offsetYDp,
                        widthDp = box.widthDp,
                        heightDp = box.heightDp,
                    )
                }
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
                // DR-5 (D-R1): ONE px→sp conversion. The on-screen em is
                // `fontSizePt * transform.scale` px (the single transform, OW-9); in sp
                // that is px/density — exactly what [freeTextOverlayFontSizeSp]
                // returns. The delivered build divided by density a SECOND time via
                // `Density.Float.toSp()` (`with(density){ (px/density.density).toSp() }`),
                // shrinking the on-screen size by density²: at density 3.0 a 12 pt item
                // rendered ~2.3 sp (~7 px ink — a speck), at the client's ~3.5 class it
                // hit the 1 sp floor ≈ 3.5 px em — "the text does not appear over the
                // PDF" while the S06 editor frame (single conversion) still rendered.
                fontSize = freeTextOverlayFontSizeSp(item.fontSizePt, transform.scale, density.density),
                color = Color.Black,
                modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(anchorX.toInt(), topY.toInt()) },
            )
        }

        // Placed signatures (committed ones in browse; the active one in S04b).
        // FR-3: each placement renders its OWN ink snapshot — not the saved signature.
        // FR-2: while an EXISTING placement's draft edit is active, the ORIGINAL's
        // browse ink is SUPPRESSED (no double rendering) — only the draft renders.
        val active = graph.activePlacement
        val drawn = placementsToDraw(
            committed = graph.signaturePlacements,
            active = active,
            signPlaceMode = graph.mode == AppMode.SignPlace,
            suppressedIndex = graph.editingPlacementIndex,
        )
        drawn.forEach { placement ->
            PlacedSignatureInk(graph, placement, transform, density.density)
        }
    }
}

/**
 * The master's check over a checked checkbox widget (ACC3 F2: kept as accepted —
 * the synthesized on-appearance renders on the tiles; this overlay is the visible
 * mark in the widget rect). ACC4 R2: the offset/size are VALUES derived by
 * [DocumentStateOverlay] (which reads `surfaceFrame`), so the mark re-positions on
 * every fit/pan/zoom — it never freezes its first, pre-fit position.
 */
@Composable
private fun BoxScope.CheckboxMark(offsetXDp: Float, offsetYDp: Float, sizeDp: Float) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        Modifier
            .offset(offsetXDp.dp, offsetYDp.dp)
            .size(sizeDp.dp, sizeDp.dp),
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
}

/**
 * The master's M3 radio selection disc over the SELECTED kid's widget rect (ACC3 F2):
 * `primary` disc with the `onPrimary` inner dot (the S05 radio row's selected visual,
 * r 10 + r 4.5) — never the option's word. ACC4 R2: offset/size as VALUES from
 * [DocumentStateOverlay] (re-positions on every fit/pan/zoom).
 */
@Composable
private fun BoxScope.RadioDisc(offsetXDp: Float, offsetYDp: Float, sizeDp: Float) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        Modifier
            .offset(offsetXDp.dp, offsetYDp.dp)
            .size(sizeDp.dp, sizeDp.dp),
    ) {
        val r = size.minDimension / 2f
        drawCircle(colors.primary, r, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f))
        drawCircle(
            colors.onPrimary,
            4.5.dp.toPx(),
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
        )
    }
}

/**
 * The committed TEXT/DROPDOWN value in the masters' filled-field idiom (ACC4 R1):
 * the primaryContainer box with the 2 dp primary stroke (master bbox 71–249 × 301–335
 * dp + 2 dp stroke) drawn OVER the widget rect — the page tiles render the file as
 * opened at session start and never show in-session pdfbox fills, so without this
 * box a committed value is invisible on the page (the opaque fill also covers the
 * stale baked appearance — no visible double-draw). Empty values draw nothing (the
 * widget's own empty state stays visible). Position/size are VALUES derived by
 * [DocumentStateOverlay] (ACC4 R2 — re-positions on every fit/pan/zoom; a child
 * that received the transform instance would be skipped and freeze its pre-fit
 * offset). ACC3-R3 (ACC#5 R1′): the geometry comes from [committedValueBoxGeometry]
 * (ONE source for both branches — the right-edge probe binds the screen X component,
 * so the box spans the WIDGET's width: 136.3/90.8 dp per field at the fit, not
 * |screenY − screenX|), and the value's size comes from [committedValueFontSizeSp]
 * with [TextOverflow.Ellipsis] — the drawn value always fits the box.
 */
@Composable
private fun BoxScope.CommittedValueBox(
    text: String,
    offsetXDp: Float,
    offsetYDp: Float,
    widthDp: Float,
    heightDp: Float,
) {
    if (text.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .offset(offsetXDp.dp, offsetYDp.dp)
            .size(widthDp.dp, heightDp.dp)
            .background(colors.primaryContainer, shape)
            .border(2.dp, colors.primary, shape),
    ) {
        Text(
            text = text,
            // ACC3-R3 text-fit: the size derives from the box height (master ink
            // ratio, see committedValueFontSizeSp) — it tracks the zoom exactly like
            // the widget's baked content instead of fitting only at one zoom.
            fontSize = committedValueFontSizeSp(heightDp).sp,
            color = colors.onPrimaryContainer,
            maxLines = 1,
            // ACC3-R3: a value longer than the box ellipsizes INSIDE it (never
            // bleeds over the neighbouring widgets); the fixture values stay
            // untruncated — the on-device witnesses measure the real ink.
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp, end = 4.dp),
        )
    }
}

/** Screen-space geometry of the committed-value box over [widget] (dp; ACC3-R3 one source). */
internal data class CommittedValueBoxGeometry(
    val offsetXDp: Float,
    val offsetYDp: Float,
    val widthDp: Float,
    val heightDp: Float,
)

/**
 * ACC3-R3 (ACC#5 R1′): the committed-value box spans the WIDGET's screen extents.
 * `userToScreen` returns `(x, y)` — the right-edge probe must bind the FIRST
 * component (screen X); the pre-repair code bound screen Y ("`val (_, right)`"),
 * producing width = |screenY(top) − screenX(left)| (a position-dependent value that
 * covered 34 %/50 % of the fields and clipped every value to a prefix). Width from
 * the X extents, height from the Y extents; `minOf`/`abs` keep it orientation-safe.
 * Internal: the Robolectric witnesses (Acc3R3WitnessTest) pin this against the real
 * fixture geometry so the ACC #3/#4 blind spot cannot recur silently.
 */
internal fun committedValueBoxGeometry(
    transform: de.ii.pdfsigner.ui.document.surface.SurfaceTransform,
    widget: de.ii.pdfsigner.forms.FormWidget,
    density: Float,
): CommittedValueBoxGeometry {
    val (left, top) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
    val (right, _) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.right, widget.rect.top))
    val (_, bottom) = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.bottom))
    return CommittedValueBoxGeometry(
        offsetXDp = left / density,
        offsetYDp = minOf(top, bottom) / density,
        widthDp = max(abs(right - left) / density, 8f),
        heightDp = max(abs(top - bottom) / density, 8f),
    )
}

/**
 * ACC3-R3 text-fit (ACC#5 R1′): the drawn value must fit the box. Rule (masters'
 * idiom, documented choice): the master's filled field draws its value ink at
 * ~38 % of the box height (13.0 dp ink in the 34 dp master box) — that ink is the
 * value's cap-to-baseline extent (the master's value string has no descenders,
 * same glyph class as ours), and a cap measures ≈ 0.711 em — so the size is the box
 * height × 13/34 / 0.711 (≈ 0.54 × height in sp ≈ 6.7 sp at the 12.5 dp fit): the
 * value sits in the box at the master's proportion and tracks the zoom exactly
 * like the widget's baked content (NOT the pre-repair fixed 14 sp, which clipped
 * at one zoom and overflowed the fill at others; and NOT a scale derived from the
 * ACC#5 ink measurement — that 7.3 dp was itself vertically clipped by the old
 * 12.5 dp box, so it never was a clean font metric). [TextOverflow.Ellipsis] is the
 * absolute backstop for values longer than the box.
 */
private const val COMMITTED_INK_PER_BOX_HEIGHT = 13f / 34f
private const val COMMITTED_CAP_PER_SP = 0.711f

internal fun committedValueFontSizeSp(heightDp: Float): Float =
    (heightDp * COMMITTED_INK_PER_BOX_HEIGHT / COMMITTED_CAP_PER_SP).coerceAtLeast(1f)

/**
 * DR-5 (D-R1): the browse-overlay free-text item's on-screen em size in sp — the
 * single px→sp conversion for the overlay text. The on-screen em through the single
 * transform (OW-9) is `fontSizePt * scale` PIXELS; in sp that is `px / density`
 * (ONE division). `Density.Float.toSp()` would divide by density (and fontScale)
 * again — the delivered bug that shrank the overlay text by density² until it was
 * invisible on the client's device while the emulator still showed a speck. The
 * 1 sp floor keeps the text a visible minimum at extreme zoom-out (sp semantics
 * still let the user's font scale grow it).
 *
 * Internal: pinned across the density matrix by FreeTextOverlayRenderWitnessTest.
 */
internal fun freeTextOverlayFontSizeSp(fontSizePt: Float, scalePxPerPt: Float, density: Float): androidx.compose.ui.unit.TextUnit =
    (fontSizePt * scalePxPerPt / density).coerceAtLeast(1f).sp

/**
 * FR-2 (pure seam — unit-pinned by FrPlaceEditWitnessTest): the placement list the
 * browse/S04b overlay draws. Every committed placement EXCEPT the one whose draft
 * edit is active ([suppressedIndex] — no double rendering of an existing placement
 * while its re-edit draft is live), plus the active draft while S04b is open.
 */
internal fun placementsToDraw(
    committed: List<SignaturePlacement>,
    active: SignaturePlacement?,
    signPlaceMode: Boolean,
    suppressedIndex: Int?,
): List<SignaturePlacement> = buildList {
    committed.forEachIndexed { index, placement ->
        if (index != suppressedIndex) add(placement)
    }
    if (active != null && signPlaceMode) add(active)
}

/** Placed signature ink drawn through the single transform (centreline with widths).
 *
 * FR-3: the ink comes from the PLACEMENT's OWN snapshot — never the live saved
 * signature — so a recapture cannot alter an already placed signature. A legacy
 * ink-less placement draws nothing (its ink is unknown; export refuses it).
 */
@Composable
private fun BoxScope.PlacedSignatureInk(
    graph: AppGraph,
    placement: SignaturePlacement,
    transform: de.ii.pdfsigner.ui.document.surface.SurfaceTransform,
    density: Float,
) {
    val ink = placement.ink ?: return
    val strokes = de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes(ink, placement)
    val paint = Color(AppGraph.SAVED_SIGNATURE_INK)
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
                    paint,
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
        onExportShare = { graph.enterExportShare() },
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
    // S04c (DR-4, accepted master): with a stored signature and no active recapture,
    // the sheet shows the REVIEW variant — the saved ink + Capture new / Place on
    // page; "Capture new" re-enters the classic capture (saving replaces the store).
    val review = graph.savedSignature != null && !graph.captureRecapturing
    SignatureCaptureScreen(
        onClear = graph::clearCapture,
        onPlaceOnPage = if (review) graph::placeSavedSignature else graph::placeCapturedSignature,
        onBack = graph::exitToBrowse,
        onOpenPdf = openPdf,
        onExportShare = { graph.enterExportShare() },
        fileName = graph.fileName,
        page = graph.page + 1,
        pageCount = graph.pageCount,
        placeEnabled = if (review) graph.savedSignature != null else graph.captureHasInk,
        pageContent = { SurfaceHost(graph) },
        captureContent = {
            AndroidView(
                factory = { graph.captureSurface },
                modifier = Modifier.fillMaxSize(),
            )
        },
        reviewVariant = review,
        savedInkContent = { SavedInkPreview(graph.savedSignature) },
        onCaptureNew = graph::startRecapture,
    )
}

/**
 * S04c (DR-4): the stored signature's ink drawn inside the review box — the strokes'
 * natural bounds (y-up user space) scaled to fit the box with a margin, segments
 * as round-capped lines at their per-point widths, in the signature's own colour.
 */
@Composable
private fun BoxScope.SavedInkPreview(signature: SavedSignature?) {
    if (signature == null) return
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val bounds = SignatureGeometry.inkBounds(signature.strokes)
        if (bounds.width <= 0f || bounds.height <= 0f) return@Canvas
        val margin = 12.dp.toPx()
        val scale = minOf(
            (size.width - 2 * margin) / bounds.width,
            (size.height - 2 * margin) / bounds.height,
        ).coerceAtLeast(0f)
        if (scale <= 0f) return@Canvas
        // Map natural (y-up) → canvas (y-down): fit centered.
        fun mapX(x: Float) = margin + (x - bounds.left) * scale +
            ((size.width - 2 * margin) - bounds.width * scale) / 2f
        fun mapY(y: Float) = margin + (bounds.top - y) * scale +
            ((size.height - 2 * margin) - bounds.height * scale) / 2f
        for (stroke in signature.strokes) {
            for (i in 0 until stroke.points.size - 1) {
                val a = stroke.points[i]
                val b = stroke.points[i + 1]
                drawLine(
                    color = androidx.compose.ui.graphics.Color(stroke.colorArgb),
                    start = androidx.compose.ui.geometry.Offset(mapX(a.x), mapY(a.y)),
                    end = androidx.compose.ui.geometry.Offset(mapX(b.x), mapY(b.y)),
                    strokeWidth = ((a.width + b.width) / 2f * scale).coerceAtLeast(1f),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ S04b (placement)

@Composable
private fun SignPlaceHost(graph: AppGraph, openPdf: () -> Unit) {
    SignaturePlacementScreen(
        // FR-4 (S04b_cancel, wiring): the Cancel pill's abort-without-commit path —
        // the AppGraph seam (L2): an EXISTING placement's edit rolls back to its
        // committed original, a NEW draft is discarded, the mode returns to Browse.
        onCancel = graph::cancelPlacementEdit,
        onDelete = graph::deleteActivePlacement,
        onDone = graph::finalizePlacement,
        onBack = graph::exitToBrowse,
        onShare = { graph.enterExportShare() },
        onOpenPdf = openPdf,
        onExportShare = { graph.enterExportShare() },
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

/**
 * The active placement's dashed frame + handles at its REAL bounds (S04b master).
 * Internal (FR-10): the handle-resize witness composes this PRODUCTION overlay.
 * FR-10: the four corner handles carry a drag-to-rescale wiring — the frame rect in
 * screen px (already mapped for drawing) becomes the rescale glue's geometry, and
 * the gesture callbacks drive [PlacementHandleRescale] → the same
 * beginRescale/rescaleBy/endRescale machine the pinch path drives.
 */
@Composable
internal fun BoxScope.PlacementFrameOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val transform = graph.surface.surfaceTransform ?: return
    val placement = graph.activePlacement ?: return
    // FR-3: the frame tracks the placement's OWN snapshot bounds — never the live
    // saved signature (a recapture cannot move an active placement's frame).
    val ink = placement.ink ?: return
    val bounds = de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedBounds(ink, placement)

    val tl = transform.userToScreen(placement.page, PdfPoint(bounds.left, bounds.top))
    val br = transform.userToScreen(placement.page, PdfPoint(bounds.right, bounds.bottom))
    val leftPx = minOf(tl.first, br.first)
    val topPx = minOf(tl.second, br.second)
    val rightPx = maxOf(tl.first, br.first)
    val bottomPx = maxOf(tl.second, br.second)
    val w = (rightPx - leftPx) / density.density
    val h = (bottomPx - topPx) / density.density
    if (w <= 0f || h <= 0f) return

    Box(Modifier.offset((leftPx / density.density).dp, (topPx / density.density).dp).size(w.dp, h.dp)) {
        // One rescale glue per transform (recreated per attach, like the pinch's
        // SignaturePlacementInput binding); a running gesture keeps calling the
        // CURRENT instance through rememberUpdatedState.
        val rescaler = remember(transform) {
            PlacementHandleRescale(transform, graph.placementController)
        }
        val current = rememberUpdatedState(rescaler)
        SignaturePlacementFrame(
            Modifier.fillMaxSize(),
            onHandleDragStart = { corner ->
                current.value.begin(
                    corner,
                    PlacementHandleRescale.FrameRect(leftPx, topPx, rightPx, bottomPx),
                    placement.page,
                )
            },
            onHandleDragBy = { corner, cumulativePx ->
                current.value.dragBy(corner, cumulativePx)
                // The gesture bypasses the touch router — refresh the mirror so the
                // frame/ink recompose live (the router does this per event).
                graph.syncActivePlacementFromController()
            },
            onHandleDragEnd = {
                current.value.end()
                graph.syncActivePlacementFromController()
            },
        )
    }
}

// ------------------------------------------------------------------ S05 (field editors)

@Composable
private fun FieldEditorHost(graph: AppGraph, openPdf: () -> Unit) {
    val field = graph.editingField ?: return
    val candidates = graph.fields.filter { it.type in setOf(de.ii.pdfsigner.forms.FormFieldType.TEXT, de.ii.pdfsigner.forms.FormFieldType.DROPDOWN, de.ii.pdfsigner.forms.FormFieldType.RADIO) }
    fun step(f: de.ii.pdfsigner.forms.FormField): FieldStep {
        val w = f.widgets.firstOrNull()
        return FieldStep(w?.pageIndex ?: -1, w?.rect?.left ?: 0f, w?.rect?.top ?: 0f)
    }
    val sortedSteps = fieldReadingOrder(candidates.map(::step))
    val remaining = candidates.toMutableList()
    val ordered = sortedSteps.mapNotNull { key -> remaining.firstOrNull { step(it) == key }?.also { remaining.remove(it) } }
    val index = ordered.indexOf(field).coerceAtLeast(0)
    val density = LocalDensity.current
    val focusRequester = remember(field.qualifiedName) { FocusRequester() }
    var sheetTop by remember { mutableStateOf<Float?>(null) }
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    val widget = field.widgets.firstOrNull()
    val transform = graph.surface.surfaceTransform
    val location = IntArray(2).also { graph.surface.getLocationInWindow(it) }
    val rect = if (widget != null && transform != null) {
        val a = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.left, widget.rect.top))
        val b = transform.userToScreen(widget.pageIndex, PdfPoint(widget.rect.right, widget.rect.bottom))
        androidx.compose.ui.geometry.Rect(minOf(a.first, b.first), minOf(a.second, b.second), maxOf(a.first, b.first), maxOf(a.second, b.second))
    } else null
    LaunchedEffect(field.qualifiedName, sheetTop) {
        val top = sheetTop
        if (top != null && rect != null) {
            val excess = autoPanExcessPx(location[1].toFloat(), rect.bottom, with(density) { 8.dp.toPx() }, top)
            if (excess > 0) graph.surface.panSurfaceBy(0f, -excess)
        }
    }
    LaunchedEffect(field.qualifiedName) {
        if (field.type == de.ii.pdfsigner.forms.FormFieldType.TEXT) focusRequester.requestFocus()
    }
    Box(Modifier.fillMaxSize()) {
        SurfaceHostScreen(graph, openPdf)
        SheetOverlay(onDismissRequest = graph::exitToBrowse, overScrim = {
            if (rect != null) {
                Box(Modifier.offset { IntOffset(location[0], location[1]) }.size(
                    with(density) { graph.surface.width.toDp() }, with(density) { graph.surface.height.toDp() },
                ).clipToBounds()) {
                    Box(Modifier.offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }.size(
                        with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() },
                    )) {
                        FreeTextPreviewFrame(text = graph.fieldEditorText(field), sizePt = graph.editingSizePt.toInt(), modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }, sheet = {
            Box(Modifier.onGloballyPositioned { sheetTop = it.boundsInWindow().top }) {
            PdfSignerSheet(paneTitle = "Form field", minHeight = FieldEditorSheetHeight) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    val colors = MaterialTheme.colorScheme
                    // Never the raw AcroForm name (ACC it-1 P2): the masters' subtitle is
                    // "<label> · field N of M" — with no /TU exposed by the engine the label
                    // degrades to the ordinal only ("Field 2 of 43").
                    val ordinal = "Field ${index + 1} of ${ordered.size}"
                    Spacer(Modifier.height(16.dp))
                    // S06-identical title block: 20 sp `sheetTitle` onSurface, 13 sp `caption`
                    // onSurfaceVariant (master: 20 sp #1D1B20 / 13 sp #49454F; dark 13.2:1 / 10.0:1).
                    Text("Form field", style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(ordinal, style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    // Master row order: title, subtitle, Previous/Next pills (y 680–724), input.
                    FieldNavRow(index = index, count = ordered.size,
                        onPrevious = { ordered.getOrNull(index - 1)?.let(graph::navigateField) },
                        onNext = { ordered.getOrNull(index + 1)?.let(graph::navigateField) })
                    Spacer(Modifier.height(8.dp))
                    if (field.type == de.ii.pdfsigner.forms.FormFieldType.TEXT) {
                        // Master (S05/S08): focused editor 364×52, page fill, 2 dp `primary` stroke,
                        // caret + draft text. The sheet requests focus on open (TEXT), so the
                        // focused style is the one the user sees (ACC it-1 P2).
                        PdfSignerTextField(value = graph.fieldEditorText(field), onValueChange = { graph.setFieldEditorText(field, it) }, modifier = Modifier.fillMaxWidth().focusRequester(focusRequester), height = PdfSignerDimensions.FieldEditorHeight, borderWidth = 2.dp, borderColor = colors.primary, contentDescription = ordinal)
                        Spacer(Modifier.height(14.dp))
                        Text("Size", style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(5.dp))
                        // S06's accepted size row verbatim: A- x24–76, "N pt" centred x126,
                        // A+ x160–212, Done 152×48 filled INSIDE the row at x236–388.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StepperPill("A-", "Smaller text", graph.editingSizePt > 6f) { graph.stepFieldSize(false) }
                            Spacer(Modifier.width(16.dp))
                            Box(Modifier.width(68.dp), contentAlignment = Alignment.Center) { Text("${graph.editingSizePt.toInt()} pt", style = MaterialTheme.typography.fieldText, color = colors.onSurface) }
                            StepperPill("A+", "Larger text", graph.editingSizePt < 72f) { graph.stepFieldSize(true) }
                            Spacer(Modifier.width(24.dp))
                            PdfSignerButton(text = "Done", onClick = graph::commitFieldEditor, modifier = Modifier.weight(1f))
                        }
                    } else {
                        field.options.forEach { option ->
                            TextButton(onClick = {
                                graph.applyFieldFill(field.qualifiedName, if (field.type == de.ii.pdfsigner.forms.FormFieldType.RADIO) FieldValue.Radio(option) else FieldValue.Dropdown(option))
                                graph.exitToBrowse()
                            }) { Text(option) }
                        }
                        PdfSignerButton(text = "Done", onClick = graph::commitFieldEditor, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            }
        })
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
    // FR-8 (S06 ghost defect round): consume the frame counter so the ghost's dp
    // offset recomposes on every pan/zoom (RV pass-1 P2, exec-14b75132) — while S06
    // is open, touches outside the item frame fall through to the surface's pan/zoom
    // regime, so without this read the ghost would transiently diverge from the item
    // frame (DocumentStateOverlay reads the same counter).
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame
    // ACC it-2 (board P2 note, S06 regression): an engine default OUTSIDE the ladder
    // (the harness page's surrounding-text inference resolved 1 pt) must not open S06
    // with an out-of-ladder stepper ("1 pt", A- dead because 1 > 6 is false). Snap the
    // placement to the accepted 18 pt default ONCE per selection, through the SAME
    // seam the A+/A- taps use — ghost, item frame and stepper then agree. Idempotent:
    // the resized placement re-runs the effect in-ladder and does nothing.
    LaunchedEffect(selected) {
        val size = selected.effectiveSizePt
        if (size < FreeTextSizeRange.start || size > FreeTextSizeRange.endInclusive) {
            graph.resizeSelectedFreeText(SampleData.SampleTextSizePt)
        }
    }
    FreeTextScreen(
        onDone = graph::commitFreeText,
        onBack = graph::exitToBrowse,
        onShare = { graph.enterExportShare() },
        onOpenPdf = openPdf,
        onExportShare = { graph.enterExportShare() },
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
        // FR-5 (S06_preview, wiring): the placement-preview ghost — the selected
        // item's target rect + text + size + SHARED text style from the AppGraph seam
        // (the SAME geometry AND style the final item overlay renders; null when
        // nothing is selected).
        // FR-8: the delivered `remember(surfaceFrame)` was STALE for editor changes —
        // resizeSelectedFreeText/editSelectedFreeText REPLACE the selected placement
        // WITHOUT bumping the frame counter, so the ghost kept the previous size's
        // geometry; the DIRECT call subscribes through the state reads inside
        // [AppGraph.freeTextPreviewState] (selectedFreeText, the live drag preview),
        // so every text/size edit recomposes the ghost with the new size + style.
        previewState = graph.freeTextPreviewState(),
        pageContent = {
            SurfaceHost(graph)
            DocumentStateOverlay(graph)
        },
        itemOverlay = { FreeTextFrameOverlay(graph) },
    )
}

/**
 * The selected free-text item's frame (ACC3 F8/OW-84): the box is the CONTENT-MEASURED
 * geometry from the ONE source ([AppGraph.freeTextFrameRectFor] —
 * [de.ii.pdfsigner.ui.document.freetext.FreeTextFrameGeometry]): text + caption + the
 * master's 20/14 paddings. While a drag runs, the LIVE preview (screen-space offset
 * only — no conversion, no engine call mid-drag, FTMOVE §7) carries the frame with
 * the finger; the engine move happens once, at release.
 */
@Composable
private fun BoxScope.FreeTextFrameOverlay(graph: AppGraph) {
    val density = LocalDensity.current
    @Suppress("UNUSED_EXPRESSION") graph.surfaceFrame // recompose on scroll/zoom
    val selected = graph.selectedFreeText ?: return
    val base = graph.freeTextFrameRectFor(selected) ?: return
    val preview = graph.freeTextDragPreview ?: Offset.Zero
    val item = selected.item
    // FR-9 (S06 ghost defect round): the ONE style seam — the SAME computed style the
    // placement-preview ghost renders ([AppGraph.freeTextStyleFor] feeds both
    // [AppGraph.freeTextPreviewState] and this overlay; the delivered overlay
    // computed its own copy here while the ghost kept the default 17 sp style — the
    // two flows diverged in the rendered text size).
    val textStyle = graph.freeTextStyleFor(selected) ?: return

    Box(
        Modifier
            .offset {
                androidx.compose.ui.unit.IntOffset(
                    (base.left + preview.x).toInt(),
                    (base.top + preview.y).toInt(),
                )
            }
            .size(
                with(density) { base.width().toDp() },
                with(density) { base.height().toDp() },
            ),
    ) {
        de.ii.pdfsigner.ui.chrome.FreeTextItemFrame(
            text = item.text,
            sizePt = item.fontSizePt.toInt(),
            modifier = Modifier.fillMaxSize(),
            textStyle = textStyle,
        )
    }
}

// ------------------------------------------------------------------ shared chrome pieces

/**
 * G3 (UX_FR16 — the S08 auto-pan rule, verbatim, on LIVE bounds): before focusing, the tapped
 * widget's rect must sit fully in the visible band ABOVE the sheet/IME. The widget's bottom edge
 * in WINDOW px is the surface's window top + the transform-mapped rect bottom (surface px); the
 * excess is how far that edge (+ 8 dp margin) reaches below the sheet's live top — the caller
 * pans the surface UP by exactly that. No chrome constant enters (the taller FR-16 window
 * changes the numbers, never the rule); the sheet top is measured where the sheet really is,
 * IME-lifted or not. Internal: pinned by Fr16GuardsWitnessTest against the FR-16 window.
 */
internal fun autoPanExcessPx(
    surfaceTopInWindow: Float,
    widgetBottomInSurface: Float,
    marginPx: Float,
    sheetTopInWindow: Float,
): Float = surfaceTopInWindow + widgetBottomInSurface + marginPx - sheetTopInWindow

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
