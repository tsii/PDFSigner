package de.ii.pdfsigner.ui.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.forms.FormField
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.freetext.FreeTextPlacement
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.freetext.FreeTextDragInput
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.FileSignatureStore
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput
import de.ii.pdfsigner.ui.document.signature.commitSignaturePlacement
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import java.io.File
import kotlin.math.sin

/**
 * The interaction-mode state machine (T13 Phase B) — one mode at a time, one input
 * regime at a time (penActive discipline):
 *
 * - [Browse] — S02: pan/zoom + tap routing (form fields, freetext placement).
 * - [PenSheet] — S03: the pen sheet (scrim over the page); the pen is ALREADY active
 *   (the sig-field contract [de.ii.pdfsigner.core.SurfaceLayer.activatePen] opens it
 *   directly); Done arms drawing on the page.
 * - [PenArmed] — S02 with the pen active: touch runs the T4b ink path; committed
 *   strokes land in [DocState.inkStrokes].
 * - [FreeText] — S06: the selected free-text item's edit sheet.
 * - [SignCapture] — S04: the signature capture sheet.
 * - [SignPlace] — S04b: insert-by-tap / drag / pinch via the T8 controller.
 * - [FieldEditor] — S05: the tapped field's editor sheet.
 * - [ExportShare] — S07 (Phase D).
 */
enum class AppMode {
    Browse,
    PenSheet,
    PenArmed,
    FreeText,
    SignCapture,
    SignPlace,
    FieldEditor,
    ExportShare,
}

/** Per-document preparation result (computed on the open dispatcher). */
class OpenedDocument(
    val fields: List<FormField>,
    val initialValues: Map<String, FieldValue>,
    val freeTextEngine: FreeTextEngine,
)

/**
 * The app-wide state graph (T13 wiring): owns the ONE [DocumentSurface] (pan/zoom +
 * ink) and the capture surface (S04), the open state machine, the DocState (the
 * cross-lane contract), the forms engine routing, the free-text engine, the signature
 * store/controller and — phase by phase — session persistence and save/share glue.
 *
 * Coordinate discipline: everything the graph exposes is UI state or contract data —
 * never screen-space geometry; the single
 * [de.ii.pdfsigner.ui.document.surface.SurfaceTransform] owns conversion.
 */
class AppGraph internal constructor(
    private val appContext: Context,
    /** The one document surface view (created here, embedded by the host composable). */
    val surface: DocumentSurface,
    /** Open-state observer seam for tests. */
    private val onOpenStateChanged: (OpenState) -> Unit = {},
) {

    // ------------------------------------------------------------------ UI state

    var openState: OpenState by mutableStateOf(OpenState.Empty)
        private set
    var mode: AppMode by mutableStateOf(AppMode.Browse)
        private set

    var page: Int by mutableIntStateOf(0)
        private set
    var pageCount: Int by mutableIntStateOf(0)
        private set
    var fileName: String by mutableStateOf("")
        private set

    /** Frame counter bumping on every surface scroll/zoom change (overlay recomposition). */
    var surfaceFrame: Int by mutableIntStateOf(0)
        private set

    var session: RealDocumentSession? = null
        private set

    /** The contract fill state — THE cross-lane heart (rebuilt on every mutation). */
    var docState: DocState? by mutableStateOf(null)
        private set

    // ---- pen (S03 / D-F3-pen / D-F3-styles)
    var penColour: PenColour by mutableStateOf(PenColour.Black)
    var penThicknessPt: Float by mutableStateOf(3.0f)
    var selectedTool: DocumentTool? by mutableStateOf(null)
        private set

    // ---- fields (S05 / D-F2)
    var fields: List<FormField> by mutableStateOf(emptyList())
        private set
    var fieldValues: Map<String, FieldValue> by mutableStateOf(emptyMap())
        private set
    var editingField: FormField? by mutableStateOf(null)
        private set
    var editingText: String by mutableStateOf("")

    // ---- ink (T4b / D-F3-pen)
    val inkStrokes = mutableStateListOf<InkStroke>()

    // ---- free text (S06 / D-F4)
    val freeTexts = mutableStateListOf<FreeTextPlacement>()
    var selectedFreeText: FreeTextPlacement? by mutableStateOf(null)
        private set
    private var freeTextEngine: FreeTextEngine? = null

    /**
     * The live S06 drag preview (T13-R2, FTMOVE §7): the selected item's frame offset
     * in SCREEN pixels while a drag runs — pure screen-space preview, no conversion and
     * no engine call mid-drag; `null` when no drag is in flight (the frame renders at
     * its anchor).
     */
    var freeTextDragPreview: Offset? by mutableStateOf(null)
        private set
    private var freeTextDragInput: FreeTextDragInput? = null
    private var freeTextDragTransform: SurfaceTransform? = null

    // ---- signature (S04/S04b / D-F3-store)
    val signatureStore = FileSignatureStore(File(appContext.filesDir, "signature.sig"))
    var savedSignature: SavedSignature? by mutableStateOf(null)
        private set
    var activePlacement: SignaturePlacement? by mutableStateOf(null)
        private set
    val signaturePlacements = mutableStateListOf<SignaturePlacement>()

    /** The S04 capture surface (detached; every event runs the T4b ink path). */
    val captureSurface: DocumentSurface = DocumentSurface(appContext).apply {
        penAlwaysActiveForCapture()
    }

    /** True when the capture surface holds ink ("Place on page" actionable). */
    var captureHasInk: Boolean by mutableStateOf(false)
        private set

    private val placementController = SignaturePlacementController(
        // OW-61: THE production call site of the page-geometry seam — the MediaBox of
        // the placement's page over the transform seam (PageLayout.mediaBoxes of the
        // attached surface's single transform).
        pageMediaBox = { surface.mediaBoxes.getOrNull(it) },
    )
    private var placementInput: SignaturePlacementInput? = null
    private var placementTransform: de.ii.pdfsigner.ui.document.surface.SurfaceTransform? = null

    private val formsEngine = PdfBoxFormEngine()

    // ------------------------------------------------------------------ session (Phase C, D-F6)

    /** The WIP session store (frozen contract impl over the app-private file). */
    val sessionStore = de.ii.pdfsigner.session.SessionStoreImpl(
        de.ii.pdfsigner.ui.app.AppSessionStorage(java.io.File(appContext.filesDir, "session.pss")),
    )

    /** The persisted SAF save target (OW-77) — lives with the session. */
    private val saveTargetFile = java.io.File(appContext.filesDir, "save_target.txt")

    /** A persisted WIP waiting for its document to reopen (cold-start restore). */
    private var pendingRestore: SessionState? = null

    /**
     * Refuse + inform, never wipe: the message shown when the persisted WIP cannot be
     * consumed (newer schema / corrupt bytes) — the WIP stays on storage untouched.
     */
    var sessionNotice: String? by mutableStateOf(null)
        private set

    /** The save/share engine of the open document (Phase D; rebuilt per document). */
    var saveShare: de.ii.pdfsigner.saveshare.SaveShareEngine? = null
        private set

    init {
        when (val result = sessionStore.loadResult()) {
            is de.ii.pdfsigner.session.LoadResult.Loaded -> pendingRestore = result.state
            de.ii.pdfsigner.session.LoadResult.Empty -> Unit
            is de.ii.pdfsigner.session.LoadResult.UnreadableVersion -> sessionNotice =
                "app_session_newer_version:${result.schemaVersion}"
        }
    }

    // ------------------------------------------------------------------ open (Phase A, OW-46)

    private val opener = DocumentOpener(
        context = appContext,
        onOpened = ::onOpened,
        onFailed = ::onFailedOpen,
        prepare = { session ->
            OpenedDocument(
                fields = formsEngine.enumerateFields(session.document),
                initialValues = formsEngine.readFieldValues(session.document),
                freeTextEngine = FreeTextEngine(freeTextDefaults(session.document.pdf)),
            )
        },
    )

    init {
        surface.onPageChanged = { p, count -> page = p; pageCount = count }
        surface.onScrollChanged = { surfaceFrame++ }
        surface.onStrokeCommitted = { stroke ->
            inkStrokes.add(stroke)
            rebuildDocState()
        }
        captureSurface.onStrokeCommitted = { captureHasInk = captureSurface.strokes.isNotEmpty() }
        savedSignature = (signatureStore.load() as? de.ii.pdfsigner.ui.document.signature.LoadResult.Saved)?.signature
    }

    // ------------------------------------------------------------------ open flow

    fun openDocument(uri: Uri) {
        exitAllModes()
        openState = OpenState.Loading
        onOpenStateChanged(openState)
        opener.open(uri)
    }

    fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.let(::openDocument)
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                (stream ?: intent.data)?.let(::openDocument)
            }
        }
    }

    /**
     * Cold-start restore (T13 Phase C): reopens the persisted WIP's document when the
     * launch carries no PDF intent. Returns true when a reopen was started.
     */
    fun restoreOnLaunch(): Boolean {
        val pending = pendingRestore ?: return false
        openDocument(android.net.Uri.parse(pending.documentUri.value))
        return true
    }

    private fun onOpened(session: RealDocumentSession, uri: Uri, prepared: OpenedDocument) {
        this.session = session
        fileName = queryDisplayName(uri)
        openUriString = uri.toString()
        fields = prepared.fields
        fieldValues = prepared.initialValues
        freeTextEngine = prepared.freeTextEngine
        page = 0
        pageCount = session.pageCount
        inkStrokes.clear()
        freeTexts.clear()
        signaturePlacements.clear()
        selectedFreeText = null
        selectedTool = null
        saveShare = buildSaveShareEngine(uri)
        // OW-77: restore the persisted save target with the session (re-save survives
        // a cold process restart — same destination, no picker again).
        if (saveTargetFile.isFile) {
            saveTargetFile.readText().takeIf { it.isNotBlank() }?.let { saved ->
                try {
                    saveShare?.restoreSavedTarget(saved)
                } catch (e: Exception) {
                    android.util.Log.w("AppGraph", "persisted save target unreadable: ${e.message}")
                }
            }
        }
        surface.attach(session.tileSource, session.mediaBoxes)
        enterMode(AppMode.Browse)
        rebuildDocState()
        // Cold-restart WIP: the SAME document uri rehydrates every input (D-F6).
        val pending = pendingRestore
        if (pending != null && pending.documentUri.value == uri.toString()) {
            applyWip(pending.doc)
        }
        pendingRestore = null
        // Take the persistable grant when the hand-over offers one (SAF pickers do;
        // ACTION_VIEW grants are temporary — the try/catch refuses, never guesses).
        try {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Not persistable (e.g. a VIEW grant) — cold restart may not reopen this uri.
        }
        openState = OpenState.Opened
        onOpenStateChanged(openState)
    }

    /** The open document's uri (session identity). */
    private var openUriString: String? = null

    /**
     * The save/share engine assembled per document (Phase D). The OW-2 hand-over:
     * [de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes] binds the
     * signature store's ink to the exporter AT APP ASSEMBLY — the exporter rejects a
     * placement without ink (no silent loss).
     */
    /** T13 test seam: re-run the DocState rebuild + session save after raw list edits. */
    internal fun rebuildDocStateForTesting() = rebuildDocState()

    /** T13 test seam: stage a persisted WIP as if a cold start had loaded it. */
    internal fun stageRestoreForTesting(state: SessionState) {
        pendingRestore = state
    }

    /**
     * T13 test seam: the save/share engine factory (the Robolectric tier injects a
     * ShareSender with a test content-Uri factory — the manifest FileProvider cannot
     * resolve without PackageManager resources there; T10 evidence).
     */
    internal var saveShareFactory: (uri: Uri, displayName: String) -> de.ii.pdfsigner.saveshare.SaveShareEngine =
        { uri, name ->
            val exporter = de.ii.pdfsigner.export.PdfBoxExporter(
                opener = de.ii.pdfsigner.saveshare.resolverOpener(appContext),
                signatureInk = de.ii.pdfsigner.export.SignatureInkProvider { placement ->
                    val sig = savedSignature
                        ?: error("no saved signature for placement on page ${placement.page} — refusing ink-less export")
                    de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes(sig, placement)
                },
            )
            de.ii.pdfsigner.saveshare.SaveShareEngine(
                context = appContext,
                exporter = exporter,
                sourceUri = CoreUri(uri.toString()),
                displayName = name,
            )
        }

    private fun buildSaveShareEngine(uri: Uri): de.ii.pdfsigner.saveshare.SaveShareEngine =
        saveShareFactory(uri, fileName)

    /**
     * T13 test seam: put an externally prepared session live (the Robolectric tier
     * cannot build the platform PdfRenderer; tests inject the real engine document
     * + a fake tile source). Same path as a real open.
     */
    internal fun injectSessionForTesting(
        session: RealDocumentSession,
        uri: Uri,
        prepared: OpenedDocument,
    ) = onOpened(session, uri, prepared)

    private fun onFailedOpen(reason: OpenState.Failed.Reason) {
        openState = OpenState.Failed(reason)
        onOpenStateChanged(openState)
    }

    fun dismissError() {
        if (openState is OpenState.Failed) {
            openState = OpenState.Empty
            onOpenStateChanged(openState)
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        val fallback = uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
        return try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: fallback
                    else fallback
                } else fallback
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    // ------------------------------------------------------------------ multipage nav (D-F1-multipage)

    fun jumpToPage(oneBased: Int) {
        val target = oneBased.coerceIn(1, maxOf(pageCount, 1)) - 1
        if (target != page) surface.scrollToPage(target)
    }

    /**
     * Releases the open document's resources (activity finishing). The persisted WIP
     * STAYS (D-F6: cold restart reopens it) — only the in-memory engines close.
     */
    fun releaseDocument() {
        exitAllModes()
        session?.close()
        session = null
        surface.detach()
        docState = null
        openUriString = null
        saveShare = null
        openState = OpenState.Empty
        onOpenStateChanged(openState)
    }

    /** Forgets the persisted WIP entirely (e.g. after a successful export). */
    fun forgetWip() {
        sessionStore.clear()
        saveTargetFile.delete()
        pendingRestore = null
    }

    // ------------------------------------------------------------------ export/share (Phase D, D-F5)

    /** The S07 mode radio state (the :ui enum; mapped onto the core ExportMode). */
    var exportModeUi: de.ii.pdfsigner.ui.chrome.ExportMode by mutableStateOf(
        de.ii.pdfsigner.ui.chrome.ExportMode.Flattened,
    )
        private set

    /** The S07 filename field (initialized from ExportNaming when the dialog opens). */
    var exportFileName: String by mutableStateOf("")

    /** Export warnings surfaced per S07 (ExportResult.warnings, incl. OW-38 ValueNotBaked). */
    var exportWarnings: List<String> by mutableStateOf(emptyList())
        private set

    /** The payload waiting for its SAF destination (picker in flight). */
    var pendingExport: de.ii.pdfsigner.saveshare.SaveSharePayload? = null
        private set

    /** Heavy work runs off the main thread (same discipline as OW-46). */
    private val exportExecutor =
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "doc-export").apply { isDaemon = true }
        }
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    /** S07 opens: fresh suggested name for the selected mode (ExportNaming). */
    fun enterExportShare() {
        val engine = saveShare ?: return
        exportFileName = engine.suggestedFileName(coreExportMode(exportModeUi))
        exportWarnings = emptyList()
        pendingExport = null
        enterMode(AppMode.ExportShare)
    }

    fun onExportModeChange(mode: de.ii.pdfsigner.ui.chrome.ExportMode) {
        exportModeUi = mode
        // Re-derive the suggested name for the new mode (ExportNaming owns the shape).
        saveShare?.let { exportFileName = it.suggestedFileName(coreExportMode(mode)) }
    }

    /**
     * Share... (the S07 primary action, "saves to device and opens the system share
     * sheet"): export on the background dispatcher, then either re-save straight to
     * the remembered target ([onSaveTargetPicked] never fires) or hand the payload to
     * the SAF picker via [pendingExport].
     */
    fun exportForShare(onExportReady: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> Unit) {
        val engine = saveShare ?: return
        val state = docState ?: return
        val mode = coreExportMode(exportModeUi)
        val name = exportFileName
        exportExecutor.execute {
            val payload = try {
                engine.export(state, mode)
            } catch (e: Exception) {
                android.util.Log.w("AppGraph", "export failed: ${e.message}")
                mainHandler.post { exportWarnings = listOf("export_failed:${e.message}") }
                return@execute
            }
            mainHandler.post {
                exportWarnings = payload.warnings.map { it.describe() }
                if (engine.hasSavedTarget) {
                    try {
                        engine.reSave(payload)
                        onExportReady(payload)
                    } catch (e: Exception) {
                        android.util.Log.w("AppGraph", "re-save failed: ${e.message}")
                    }
                } else {
                    pendingExport = payload
                    onExportReady(payload) // the host launches the SAF picker with pendingExport
                }
            }
        }
    }

    /** The SAF CreateDocument result: save, then share. */
    fun onSaveTargetPicked(
        target: android.net.Uri?,
        onSaved: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> Unit,
    ) {
        val engine = saveShare
        val payload = pendingExport
        pendingExport = null
        if (target == null || engine == null || payload == null) return
        try {
            engine.save(target, payload)
            // OW-77: the target is persisted with the session (re-save survives cold start).
            saveTargetFile.writeText(target.toString())
            onSaved(payload)
        } catch (e: Exception) {
            android.util.Log.w("AppGraph", "save failed: ${e.message}")
        }
    }

    /** The share intent for a payload (T10 ShareSender — FileProvider runtime tier). */
    fun shareIntentFor(payload: de.ii.pdfsigner.saveshare.SaveSharePayload): android.content.Intent? =
        saveShare?.shareIntent(payload)

    /**
     * OW-73: staging cleanup wired AFTER the share completes (the launcher's return —
     * the user is back in the app; the one-off read grant has done its job).
     */
    fun onShareCompleted() {
        saveShare?.clearStagedShares()
    }

    /** Dismisses the surfaced export warnings (S07). */
    fun dismissExportWarnings() {
        exportWarnings = emptyList()
    }

    /** Dismisses the session notice (refuse + inform UX). */
    fun dismissSessionNotice() {
        sessionNotice = null
    }

    private fun coreExportMode(mode: de.ii.pdfsigner.ui.chrome.ExportMode): de.ii.pdfsigner.core.ExportMode =
        when (mode) {
            de.ii.pdfsigner.ui.chrome.ExportMode.Flattened -> de.ii.pdfsigner.core.ExportMode.FLATTENED_FINAL
            de.ii.pdfsigner.ui.chrome.ExportMode.Prefilled -> de.ii.pdfsigner.core.ExportMode.PREFILLED_EDITABLE_FORM
        }

    private fun de.ii.pdfsigner.export.ExportWarning.describe(): String = when (this) {
        is de.ii.pdfsigner.export.ExportWarning.ValueNotBaked ->
            "value_not_baked:$qualifiedName"
        is de.ii.pdfsigner.export.ExportWarning.FontFamilyFallback ->
            "font_family_fallback:$family"
    }

    fun shutdown() {
        opener.shutdown()
        exportExecutor.shutdownNow()
    }

    // ------------------------------------------------------------------ mode machine (Phase B)

    /** The single regime discipline: called on EVERY mode change. */
    private fun applyInputRegime() {
        when (mode) {
            AppMode.PenSheet, AppMode.PenArmed -> {
                surface.touchRouter = null
                surface.onSingleTap = null
                if (!surface.penActive) surface.activatePen()
                applyPenToSurface()
            }
            AppMode.SignPlace -> {
                surface.deactivatePen()
                val transform = surface.surfaceTransform
                // The transform is recreated per attach — the placement driver must bind
                // to the CURRENT one (the single conversion, OW-9).
                if (transform != null && transform !== placementTransform) {
                    placementTransform = transform
                    placementInput = SignaturePlacementInput(appContext, transform, placementController)
                }
                surface.onSingleTap = null
                surface.touchRouter = placementInput?.let { input ->
                    { event ->
                        val consumed = input.onTouchEvent(event)
                        activePlacement = placementController.activePlacement
                        consumed
                    }
                }
            }
            AppMode.FreeText -> {
                surface.deactivatePen()
                surface.onSingleTap = null
                // S06 "drag to move" (T13-R2, FTMOVE §7 — binding): the drag router is
                // the ONLY extra touch consumer in this mode — every event not
                // starting on the selected item's frame falls through to the pan/zoom
                // regime. The transform is recreated per attach; the drag input binds to
                // the CURRENT one (the single conversion, OW-9).
                val transform = surface.surfaceTransform
                if (transform != null && transform !== freeTextDragTransform) {
                    freeTextDragTransform = transform
                    freeTextDragInput = FreeTextDragInput(
                        transform = transform,
                        frameRect = ::freeTextFrameRect,
                        onPreview = { dx, dy -> freeTextDragPreview = Offset(dx, dy) },
                        onDragStart = ::onFreeTextDragStart,
                        onRelease = ::onFreeTextDragRelease,
                        onDragEnd = { freeTextDragPreview = null },
                    )
                }
                val dragInput = freeTextDragInput
                surface.touchRouter = dragInput?.let { input ->
                    { event -> input.onTouchEvent(event) }
                }
            }
            AppMode.FieldEditor, AppMode.SignCapture, AppMode.ExportShare -> {
                surface.deactivatePen()
                surface.touchRouter = null
                surface.onSingleTap = null
            }
            AppMode.Browse -> {
                surface.deactivatePen()
                surface.touchRouter = null
                surface.onSingleTap = ::handleBrowseTap
            }
        }
    }

    private fun exitAllModes() {
        surface.deactivatePen()
        surface.touchRouter = null
        surface.onSingleTap = null
        activePlacement = null
        freeTextDragPreview = null
        mode = AppMode.Browse
    }

    /** Tool selection from the S02 bottom bar (Pen/Text/Sign pills). */
    fun onToolSelect(tool: DocumentTool) {
        when (tool) {
            DocumentTool.Pen -> enterMode(AppMode.PenSheet)
            DocumentTool.Text -> {
                enterMode(AppMode.Browse)
                selectedTool = DocumentTool.Text
            }
            DocumentTool.Sign -> {
                val sig = savedSignature
                if (sig != null) beginPlacement(sig) else enterMode(AppMode.SignCapture)
            }
        }
    }

    fun enterMode(newMode: AppMode) {
        mode = newMode
        if (newMode != AppMode.PenArmed) selectedTool = null
        if (newMode != AppMode.FreeText) freeTextDragPreview = null
        applyInputRegime()
    }

    fun exitToBrowse() {
        selectedTool = null
        enterMode(AppMode.Browse)
    }

    // ------------------------------------------------------------------ pen (S03, D-F3-styles)

    fun onPenColourSelect(colour: PenColour) {
        penColour = colour
        applyPenToSurface()
    }

    fun onPenThicknessChange(thicknessPt: Float) {
        penThicknessPt = thicknessPt
        applyPenToSurface()
    }

    private fun applyPenToSurface() {
        val density = appContext.resources.displayMetrics.densityDpi
        surface.setPen(penThicknessPt * density / 72f, penColourArgb())
    }

    private fun penColourArgb(): Int = Color.rgb(
        (penColour.colour.red * 255).toInt(),
        (penColour.colour.green * 255).toInt(),
        (penColour.colour.blue * 255).toInt(),
    )

    /**
     * The S03 velocity preview from the REAL ink profile (Phase E): a synthetic
     * gesture (fast → slow → fast, the master's tapered stroke shape) pushed through
     * the production [ink.StrokeBuilder] at the CURRENT pen colour/thickness. The
     * returned polygon is in preview-local dp (x 16..348, y 0..54) for the :ui canvas.
     */
    fun penVelocityPreviewPolygon(): List<Float> {
        val n = 34
        val samples = ArrayList<ink.TouchSample>(n)
        var tNanos = 0L
        for (i in 0 until n) {
            val t = i / (n - 1f)
            // Ends fast, middle slow (larger dt) — the velocity-driven width profile.
            val speedFactor = 1f + 1.6f * sin(Math.PI * t).toFloat()
            tNanos += (7_000_000L * speedFactor).toLong()
            samples.add(
                ink.TouchSample(
                    x = 16f + 332f * t,
                    y = 46f * (1f - t),
                    t = tNanos,
                ),
            )
        }
        // 1 pt = 1/72"; 1 dp = 1/160" — the preview thickness in dp at the sheet scale.
        val baseDp = penThicknessPt * 160f / 72f
        val geometry = ink.StrokeBuilder.build(
            samples,
            ink.InkParameters(baseThickness = baseDp, color = penColourArgb()),
        )
        return geometry.polygon.toList()
    }

    // ------------------------------------------------------------------ capture surface (S04)

    private fun DocumentSurface.penAlwaysActiveForCapture() {
        activatePen()
        val density = appContext.resources.displayMetrics
        val ptPerPx = 72f / density.densityDpi
        // The capture box is 364×180 dp; the transform flips Y so the captured ink
        // commits in y-up PDF user space at physical size (OW-1 natural size).
        inkTransform = de.ii.pdfsigner.ui.document.InkSurfaceTransform(
            scale = ptPerPx,
            offsetX = 0f,
            offsetY = 180f * density.density * ptPerPx,
            flipY = true,
        )
        setPen(3.5f * density.density, SAVED_SIGNATURE_INK)
    }

    fun clearCapture() {
        captureSurface.detach()
        captureSurface.penAlwaysActiveForCapture()
        captureHasInk = false
    }

    /** S04 "Place on page": capture → store → the S04b placement mode. */
    fun placeCapturedSignature() {
        val strokes = captureSurface.strokes
        if (strokes.isEmpty()) return
        val signature = SavedSignature.capture(strokes)
        signatureStore.save(signature)
        savedSignature = signature
        beginPlacement(signature)
    }

    /** T13 test seam: enter placement with a given signature (capture needs real ink input). */
    internal fun beginPlacementForTesting(signature: SavedSignature) = beginPlacement(signature)

    private fun beginPlacement(signature: SavedSignature) {
        placementController.use(signature)
        activePlacement = null
        enterMode(AppMode.SignPlace)
    }

    /** S04b Done: finalize the active placement into the contract state. */
    fun finalizePlacement() {
        val placement = placementController.activePlacement
        if (placement != null) {
            val finalized = placementController.finalize()
            signaturePlacements.add(finalized)
            rebuildDocState()
        }
        activePlacement = null
        exitToBrowse()
    }

    /** S04b Delete: discard the active placement. */
    fun deleteActivePlacement() {
        if (placementController.phase is SignaturePlacementController.Phase.Placing) {
            placementController.deleteActive()
        }
        activePlacement = null
        exitToBrowse()
    }

    /** The active placement's rendered bounds (overlay layout; null = none). */
    fun activePlacementBounds() = activePlacement?.let { placement ->
        savedSignature?.let { SignatureGeometry.placedBounds(it, placement) }
    }

    // ------------------------------------------------------------------ browse taps (D-F2 / D-F4)

    private fun handleBrowseTap(hit: PageHit): Boolean {
        // Free-text tool armed: the tap places a new item (D-F4 tap-to-place).
        if (selectedTool == DocumentTool.Text) {
            placeFreeText(hit.page, hit.user)
            return true
        }
        // Form field routing (D-F2-fields / D-F2-sigfield) — the engine owns the decision.
        val field = fieldAt(hit)
        if (field != null) {
            val document = session?.document ?: return false
            return when (val outcome = formsEngine.onFieldTapped(document, field.qualifiedName, surface)) {
                is de.ii.pdfsigner.forms.TapOutcome.PenActivated -> {
                    // The contract call has already opened the pen (activatePen).
                    enterMode(AppMode.PenSheet)
                    true
                }
                is de.ii.pdfsigner.forms.TapOutcome.FillInteraction -> {
                    openFieldEditor(outcome.field)
                    true
                }
            }
        }
        return false
    }

    private fun fieldAt(hit: PageHit): FormField? = fields.firstOrNull { field ->
        field.widgets.any { w ->
            w.pageIndex == hit.page &&
                hit.user.x >= w.rect.left && hit.user.x <= w.rect.right &&
                hit.user.y >= w.rect.bottom && hit.user.y <= w.rect.top
        }
    }

    private fun openFieldEditor(field: FormField) {
        when (field.type) {
            FormFieldType.CHECKBOX -> {
                // Checkboxes toggle directly on tap (FieldValue.Checkbox contract).
                val current = (fieldValues[field.qualifiedName] as? FieldValue.Checkbox)?.checked ?: false
                applyFieldFill(field.qualifiedName, FieldValue.Checkbox(!current))
            }
            FormFieldType.SIGNATURE -> Unit // never routed here (PenActivated wins)
            else -> {
                editingField = field
                editingText = when (val v = field.value) {
                    is FieldValue.Text -> v.text
                    else -> ""
                }
                enterMode(AppMode.FieldEditor)
            }
        }
    }

    /** S05 Done / dropdown / radio selection: apply the value through the engine. */
    fun applyFieldFill(qualifiedName: String, value: FieldValue) {
        val document = session?.document ?: return
        try {
            formsEngine.fill(document, qualifiedName, value)
        } catch (e: IllegalArgumentException) {
            android.util.Log.w("AppGraph", "fill refused for $qualifiedName: ${e.message}")
            return
        }
        fieldValues = fieldValues + (qualifiedName to value)
        rebuildDocState()
    }

    fun commitFieldEditor() {
        val field = editingField ?: return exitToBrowse()
        when (field.type) {
            FormFieldType.TEXT -> applyFieldFill(field.qualifiedName, FieldValue.Text(editingText))
            FormFieldType.DROPDOWN, FormFieldType.RADIO -> Unit // committed on select
            else -> Unit
        }
        editingField = null
        exitToBrowse()
    }

    // ------------------------------------------------------------------ free text (S06, D-F4)

    fun placeFreeText(page: Int, position: PdfPoint) {
        val engine = freeTextEngine ?: return
        val placement = engine.place(page, position)
        freeTexts.add(placement)
        selectedFreeText = placement
        enterMode(AppMode.FreeText)
    }

    fun editSelectedFreeText(text: String) {
        val engine = freeTextEngine ?: return
        val selected = selectedFreeText ?: return
        val updated = engine.commitText(selected, text)
        replaceFreeText(selected, updated)
    }

    fun resizeSelectedFreeText(sizePt: Int) {
        val engine = freeTextEngine ?: return
        val selected = selectedFreeText ?: return
        val updated = engine.resize(selected, sizePt.toFloat())
        replaceFreeText(selected, updated)
    }

    private fun replaceFreeText(old: FreeTextPlacement, new: FreeTextPlacement) {
        val index = freeTexts.indexOfFirst { it === old || it.item == old.item }
        if (index >= 0) freeTexts[index] = new
        selectedFreeText = new
        rebuildDocState()
    }

    /** Removes a free-text placement from the live list (and the selection). */
    private fun removeFreeText(placement: FreeTextPlacement) {
        val index = freeTexts.indexOfFirst { it === placement || it.item == placement.item }
        if (index >= 0) freeTexts.removeAt(index)
        if (selectedFreeText === placement) selectedFreeText = null
        rebuildDocState()
    }

    /**
     * The selected item's frame in SCREEN pixels — the S06 drag hit area. The SAME
     * geometry the S06 frame overlay renders (single source: hit area and drawn frame
     * cannot diverge), inflated by the master's handle radius (the top-left handle
     * extends outside the frame box — the S06 master's grab affordance).
     */
    fun freeTextFrameRect(): RectF? {
        val transform = surface.surfaceTransform ?: return null
        val selected = selectedFreeText ?: return null
        val item = selected.item
        val (anchorX, baselineY) = transform.userToScreen(
            item.page,
            PdfPoint(item.position.x, item.position.y),
        )
        val linePx = item.fontSizePt * transform.scale
        val wPx = (item.text.length * item.fontSizePt * 0.55f * transform.scale + 16f)
            .coerceAtLeast(24f)
        val hPx = (linePx * 1.9f).coerceAtLeast(20f)
        val slopPx = de.ii.pdfsigner.ui.theme.PdfSignerDimensions.HandleRadius.value *
            appContext.resources.displayMetrics.density
        return RectF(
            anchorX - slopPx,
            baselineY - linePx - slopPx,
            anchorX + wPx + slopPx,
            baselineY - linePx + hPx + slopPx,
        )
    }

    /**
     * Drag bookkeeping (FTMOVE §7): the grab hit of the running drag — the release
     * anchor is expressed relative to it (the item never jumps under the finger).
     */
    private var freeTextGrabHit: PageHit? = null

    /** The drag START (FTMOVE §7): records the grab hit (ONE conversion, at DOWN). */
    private fun onFreeTextDragStart(grabHit: PageHit) {
        freeTextGrabHit = grabHit
    }

    /**
     * The drag release (FTMOVE §7 — binding): the release point was converted ONCE
     * (in [FreeTextDragInput], at ACTION_UP, through the single transform) and
     * resolved the page. The new anchor = release hit + grab offset (the anchor's
     * position relative to the grab point, from the drag's single start conversion).
     *
     * - Intra-page: ONE [FreeTextEngine.move] — position ONLY, no re-resolution; the
     *   placement-time default (size/stage/evidence), the resolved family and any user
     *   size override ride along verbatim. [FreeTextEngine.place] is NEVER called for
     *   an intra-page drag (it would re-resolve the default — the exact wrong
     *   behaviour).
     * - Cross-page: remove + place at the new anchor (the CONSCIOUS re-resolve of the
     *   spec — the new item gets the placement-time resolution of its NEW position);
     *   the typed text is content, not resolution, so it is re-applied through the
     *   engine's edit path ([FreeTextEngine.commitText]).
     * - A gap release never reaches here (the drag input drops it — nothing happens).
     */
    private fun onFreeTextDragRelease(releaseHit: PageHit) {
        val engine = freeTextEngine ?: return
        val selected = selectedFreeText ?: return
        val grabHit = freeTextGrabHit ?: return
        freeTextGrabHit = null
        val item = selected.item
        val newAnchor = PdfPoint(
            item.position.x + (releaseHit.user.x - grabHit.user.x),
            item.position.y + (releaseHit.user.y - grabHit.user.y),
        )
        if (releaseHit.page == item.page) {
            val moved = engine.move(selected, newAnchor)
            replaceFreeText(selected, moved)
        } else {
            val text = item.text
            removeFreeText(selected)
            placeFreeText(releaseHit.page, newAnchor)
            if (text.isNotEmpty()) editSelectedFreeText(text)
        }
    }

    /** S06 Done: leave the edit sheet (the item stays in the document). */
    fun commitFreeText() {
        selectedFreeText = null
        exitToBrowse()
    }

    // ------------------------------------------------------------------ doc state (contract heart)

    private fun rebuildDocState() {
        val count = pageCount
        if (count <= 0) {
            docState = null
            return
        }
        val currentPage = page.coerceIn(0, maxOf(count - 1, 0))
        docState = DocState(
            pageCount = count,
            currentPage = currentPage,
            fieldValues = fieldValues,
            inkStrokes = inkStrokes.toList(),
            freeTexts = freeTexts.map { it.item },
            signaturePlacements = signaturePlacements.toList(),
        )
        saveSession()
    }

    /**
     * Phase C: the WIP is saved with EVERY committed state change (D-F6: no state loss
     * through navigation, suspension or process death).
     */
    private fun saveSession() {
        val state = docState ?: return
        val uriString = openUriString ?: return
        sessionStore.save(SessionState(SESSION_SCHEMA_VERSION, CoreUri(uriString), state))
        val target = saveShare?.savedTargetString()
        if (target != null) {
            saveTargetFile.writeText(target)
        } else {
            saveTargetFile.delete()
        }
    }

    /**
     * Cold-restart rehydration (Phase C): restores every input of the persisted WIP —
     * field values, ink, free texts and signature placements — into the live views.
     * Free-text defaults are RE-RESOLVED through the engine at the restored position
     * (honest evidence, never guessed); a differing restored size becomes the user
     * override via the engine's resize.
     */
    private fun applyWip(doc: DocState) {
        fieldValues = doc.fieldValues
        // Ink: contract data re-injected into the surface (drawn through the transform).
        surface.restoreStrokes(doc.inkStrokes)
        inkStrokes.addAll(doc.inkStrokes)
        // Free texts: re-resolve defaults at the same position, then re-apply content.
        val engine = freeTextEngine
        if (engine != null) {
            doc.freeTexts.forEach { item ->
                var placement = engine.place(item.page, item.position)
                if (item.text.isNotEmpty()) placement = engine.commitText(placement, item.text)
                if (placement.effectiveSizePt != item.fontSizePt) {
                    placement = engine.resize(placement, item.fontSizePt)
                }
                freeTexts.add(placement)
            }
        }
        signaturePlacements.addAll(doc.signaturePlacements)
        // Page: reopen on the persisted page.
        if (doc.currentPage != page) surface.scrollToPage(doc.currentPage, smooth = false)
        rebuildDocState()
    }

    companion object {
        /** The masters' signature ink colour (S04/S04b stroke fill: `#1D4ED8`). */
        const val SAVED_SIGNATURE_INK: Int = 0xFF1D4ED8.toInt()
    }
}

/** Application-scoped holder: one graph per process (single-document app). */
object AppGraphHolder {
    @Volatile
    private var graph: AppGraph? = null

    fun get(context: Context): AppGraph =
        graph ?: synchronized(this) {
            graph ?: AppGraph(context.applicationContext, DocumentSurface(context.applicationContext))
                .also { graph = it }
        }
}
