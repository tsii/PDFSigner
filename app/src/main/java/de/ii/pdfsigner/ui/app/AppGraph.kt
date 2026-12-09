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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ii.pdfsigner.applog.AppLog
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.forms.FormField
import de.ii.pdfsigner.forms.FormTextSizes
import de.ii.pdfsigner.forms.TextSizeLadder
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.freetext.FreeTextPlacement
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.ShareSender
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.chrome.FreeTextFrameMetrics
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.freetext.FreeTextDragInput
import de.ii.pdfsigner.ui.document.freetext.FreeTextFrameGeometry
import de.ii.pdfsigner.ui.document.freetext.FreeTextFrameGeometry.MASTER_TEXT_LINE_RATIO
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.FileSignatureStore
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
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
 * - [SignPlace] — S04b: FR-17 auto-insert on entry (centred in the bottom third of
 *   the current page, no page tap) / drag / pinch via the T8 controller.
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
    /** Heavy-open seam for tests; production uses DocumentEngine.openWithOutcome. */
    private val openOutcome: (Context, Uri) -> DocumentEngine.Outcome =
        DocumentEngine::openWithOutcome,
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

    // ---- FR-16: fit-relative zoom + transient chrome (UX_FR16 §2 Z2–Z6, §3 C2–C4)
    /** The surface zoom as a percentage of fit-width (100 = fit-width) — drives the dock slider + chip. */
    var zoomPercent: Int by mutableIntStateOf(100)
        private set

    /**
     * C2/C4: `true` ONLY while a two-pointer zoom/pan gesture (> 100 ms) runs in Browse — the
     * one state that hides the chrome (C3 returns it ≤ 450 ms after settle). Never set in any
     * other mode: sheets, dialogs, the IME and the pen never hide chrome.
     */
    var chromeHidden: Boolean by mutableStateOf(false)
        private set

    // ---- fields (S05 / D-F2)
    var fields: List<FormField> by mutableStateOf(emptyList())
        private set
    var fieldValues: Map<String, FieldValue> by mutableStateOf(emptyMap())
        private set
    var editingField: FormField? by mutableStateOf(null)
        private set

    /** Drafts are isolated; Done commits only the active field. */
    val fieldEditorDrafts = mutableStateMapOf<String, String>()
    // Sizes are memory-only; reopening a document restores engine-computed defaults.
    private val formTextSizes = FormTextSizes()
    @Volatile private var exportTextSizes: Map<String, Float> = emptyMap()
    var editingSizePt by mutableStateOf(12f)
        private set
    fun stepFieldSize(up: Boolean) {
        editingSizePt = if (up) TextSizeLadder.increase(editingSizePt) else TextSizeLadder.decrease(editingSizePt)
    }
    fun navigateField(field: FormField) {
        commitFieldEditor()
        openFieldEditor(field)
    }

    /**
     * The draft text of [editingField] (kept as a property so existing wiring
     * witnesses read/write the tapped field's draft exactly as before).
     */
    var editingText: String
        get() = editingField?.let { fieldEditorText(it) } ?: ""
        set(value) {
            editingField?.let { fieldEditorDrafts[it.qualifiedName] = value }
        }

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

    /**
     * FR-1/FR-2 (client 2026-12-01): the committed list index of the placement whose
     * S04b edit draft is active — `null` when the current S04b session is a NEW draft
     * (the classic insert flow), non-null while an EXISTING finalized placement is
     * being re-edited. Done REPLACES this index (never appends); Delete removes
     * exactly this index (index-based — value-based deletion would kill identical
     * duplicates); Cancel/Back rolls the edit back (the original placement object
     * survives at this index) or discards the new draft.
     */
    var editingPlacementIndex: Int? by mutableStateOf(null)
        private set

    /**
     * FR-2: the ORIGINAL placement object of the active edit (rollback source for
     * [cancelPlacementEdit]); `null` for a new draft. The list itself is NOT mutated
     * while the draft runs — the original stays committed at [editingPlacementIndex]
     * until Done/Delete — so the rollback is a defensive restore-by-index.
     */
    var editingPlacementOriginal: SignaturePlacement? by mutableStateOf(null)
        private set

    /** The S04 capture surface (detached; every event runs the T4b ink path). */
    val captureSurface: DocumentSurface = DocumentSurface(appContext).apply {
        penAlwaysActiveForCapture()
        // ACC3 F5: the capture box's fill is the masters' `page` colour (theme-aware
        // resource), NOT the document-surface grey — the opaque capture surface
        // paints it over the chrome box's own background.
        // C1 AC-8: a PROVIDER, not a value — the graph is process-scoped and outlives the
        // activity, so a resolved colour would freeze the theme of the process's first
        // launch; the surface re-invokes this on every theme resolution (re-attach after a
        // system day↔night toggle, configuration change).
        backgroundColourOverrideProvider = {
            try {
                appContext.getColor(de.ii.pdfsigner.R.color.capture_surface_background)
            } catch (_: android.content.res.Resources.NotFoundException) {
                android.graphics.Color.WHITE // JVM tests: the app resource table is absent
            }
        }
    }

    /** True when the capture surface holds ink ("Place on page" actionable). */
    var captureHasInk: Boolean by mutableStateOf(false)
        private set

    /**
     * DR-4 (D-R1, S04c): with a SAVED signature, entering SignCapture first shows the
     * S04c review variant (the saved ink + "Capture new" / "Place on page" per the
     * accepted master). "Capture new" sets this flag — the sheet then behaves as the
     * classic first-time capture (blank box, Clear / Place on page); saving replaces
     * the stored signature (the one-signature invariant holds) and clears the flag.
     */
    var captureRecapturing: Boolean by mutableStateOf(false)
        private set

    // internal (FR-10): the S04b handle-rescale glue (PlacementHandleRescale, wired
    // by PlacementFrameOverlay) drives the same machine the pinch path drives — the
    // Robolectric witness composes the production overlay against it.
    internal val placementController = SignaturePlacementController(
        // OW-61: THE production call site of the page-geometry seam — full PageGeometry
        // (visual auto-placement anchor) and the RAW MediaBox (ink-bounds clamp) of the
        // placement's page over the transform seam (the attached surface's PageLayout).
        pageGeometry = { surface.pageGeometry(it) },
        pageMediaBox = { surface.mediaBoxes.getOrNull(it) },
    )

    /**
     * FR-10: the handle-rescale glue reaches the controller WITHOUT the touch router,
     * so this recompose-visible mirror (normally refreshed per routed event, see the
     * SignPlace regime) must be refreshed by the glue's callers after every handle
     * gesture step — the frame and ink track the rescale live.
     */
    internal fun syncActivePlacementFromController() {
        activePlacement = placementController.activePlacement
    }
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

    /** SF-02 (F-02): the save target is persisted as a document-bound record. */
    private val saveTargetStore = de.ii.pdfsigner.saveshare.SaveTargetStore(saveTargetFile)

    /** A persisted WIP waiting for its document to reopen (cold-start restore). */
    private var pendingRestore: SessionState? = null

    /**
     * SF-01 one-shot restore candidate. It is moved out of [pendingRestore] and the
     * persisted session is cleared BEFORE the automatic reopen starts, so process death
     * during that open cannot arm the same hostile document again. It survives only
     * until the matching open outcome (or the next explicit open/release/failure).
     */
    private var restoreInFlight: SessionState? = null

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
        // SF-07: AppGraph is process-scoped and constructed before MainActivity handles
        // a hand-over or invokes restoreOnLaunch(). Clearing here therefore happens once
        // per app/process start, including after process death when no chooser callback
        // can arrive. The chooser callbacks keep their existing cleanup; no export-start
        // cleanup races an active recipient.
        ShareSender(appContext).clearStaged()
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
        open = openOutcome,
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
        surface.onScrollChanged = {
            surfaceFrame++
            syncZoomPercent()
        }
        // FR-16 C2: the two-pointer signal (true after > 100 ms, false at settle).
        surface.onZoomGesture = ::onZoomGesture
        surface.onStrokeCommitted = { stroke ->
            inkStrokes.add(stroke)
            rebuildDocState()
        }
        captureSurface.onStrokeCommitted = { captureHasInk = captureSurface.strokes.isNotEmpty() }
        savedSignature = (signatureStore.load() as? de.ii.pdfsigner.ui.document.signature.LoadResult.Saved)?.signature
    }

    // ------------------------------------------------------------------ open flow

    fun openDocument(uri: Uri) {
        // Any explicit/user-initiated open supersedes an automatic restore candidate.
        restoreInFlight = null
        startOpen(uri)
    }

    /** Shared dispatch after the caller has resolved its restore-candidate policy. */
    private fun startOpen(uri: Uri) {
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
        // One-shot crash-loop disarm (SF-01 D): consume the persisted state and clear
        // it before any parser work starts. A crash now leaves an empty restore slot;
        // only a successful matching open re-persists a fresh WIP.
        pendingRestore = null
        restoreInFlight = pending
        sessionStore.clear()
        startOpen(android.net.Uri.parse(pending.documentUri.value))
        return true
    }

    private fun onOpened(session: RealDocumentSession, uri: Uri, prepared: OpenedDocument) {
        formTextSizes.clearAll()
        exportTextSizes = emptyMap()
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
        inklessPlacementCount = 0
        selectedFreeText = null
        selectedTool = null
        // SF-02: never carry a previous document's engine/target across an open. The
        // freshly built engine starts null; clear explicitly as the no-target baseline
        // before any restore (also covers a future reusable-engine implementation).
        saveShare = null
        val engine = buildSaveShareEngine(uri)
        saveShare = engine
        engine.clearSavedTarget()
        // SF-02: restore only when the persisted record names THIS exact document URI.
        // Legacy bare targets, malformed/newer records and foreign documents all yield
        // no target (the Save entry then follows the normal SAF picker path).
        saveTargetStore.load(uri.toString())?.let { saved ->
            try {
                engine.restoreSavedTarget(saved)
            } catch (e: Exception) {
                AppLog.w("AppGraph", "persisted_save_target_unreadable", e)
            }
        }
        surface.attach(session.tileSource, session.mediaBoxes, session.pageGeometries)
        enterMode(AppMode.Browse)
        rebuildDocState()
        // Cold-restart WIP: the SAME document uri rehydrates every input (D-F6).
        // SF-01: the automatic restore candidate lives in restoreInFlight; the legacy
        // staged slot remains for tests and warm re-arms. Both are one-shot and a
        // mismatched URI discards the candidate without applying any foreign state.
        val staged = pendingRestore
        val inFlight = restoreInFlight
        pendingRestore = null
        restoreInFlight = null
        when {
            staged != null && staged.documentUri.value == uri.toString() -> applyWip(staged.doc)
            inFlight != null && inFlight.documentUri.value == uri.toString() -> applyWip(inFlight.doc)
        }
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

    /** SF-01 test seam: observe the one-shot automatic-restore candidate. */
    internal val restoreInFlightForTesting: SessionState?
        get() = restoreInFlight

    /**
     * T13 test seam: the save/share engine factory (the Robolectric tier injects a
     * ShareSender with a test content-Uri factory — the manifest FileProvider cannot
     * resolve without PackageManager resources there; T10 evidence).
     */
    internal var saveShareFactory: (uri: Uri, displayName: String) -> de.ii.pdfsigner.saveshare.SaveShareEngine =
        { uri, name ->
            val exporter = de.ii.pdfsigner.export.PdfBoxExporter(
                opener = de.ii.pdfsigner.saveshare.resolverOpener(appContext),
                textSizes = { exportTextSizes },
                signatureInk = de.ii.pdfsigner.export.SignatureInkProvider { placement ->
                    // FR-3: the export reads the placement's OWN ink snapshot — a
                    // recapture after placement can never alter the exported ink.
                    // Fail closed (OW-38 precedent): a placement WITHOUT a snapshot
                    // (legacy, unsnapshotable at restore) is refused loudly, never
                    // silently substituted from the live store nor silently dropped.
                    val ink = placement.ink
                        ?: error(
                            "placement on page ${placement.page} carries no ink snapshot — " +
                                "refusing ink-less export (FR-3)",
                        )
                    de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes(ink, placement)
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
        // A failed automatic restore must not retry on the next launch. The persisted
        // one-shot was already cleared before the open; discard the in-memory candidate.
        restoreInFlight = null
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
        restoreInFlight = null
        session?.close()
        session = null
        surface.detach()
        docState = null
        openUriString = null
        saveShare = null
        // T14R F1 repair (deputy ruling exec-d6b7dab2): re-arm the WIP restore from
        // the persisted store before going Empty. The previous open CONSUMED
        // pendingRestore (onOpened), so after BACK-in-Browse a WARM re-open of the
        // SAME uri opened fresh and the next persist rewrote session.pss WITHOUT the
        // WIP (on-device F1: free text lost). Cold-launch parity: a warm same-URI
        // re-open now rehydrates exactly like a cold start. onOpened's uri match
        // keeps other documents isolated, and forgetWip() — which CLEARS the store —
        // still wins: the re-arm loads nothing after it. loadResult(), not the legacy
        // null-bridge load(): the refuse+inform semantics (UnreadableVersion)
        // mirror init (OW-6) instead of being conflated with Empty.
        when (val result = sessionStore.loadResult()) {
            is de.ii.pdfsigner.session.LoadResult.Loaded -> pendingRestore = result.state
            de.ii.pdfsigner.session.LoadResult.Empty -> Unit
            is de.ii.pdfsigner.session.LoadResult.UnreadableVersion ->
                sessionNotice = "app_session_newer_version:${result.schemaVersion}"
        }
        openState = OpenState.Empty
        onOpenStateChanged(openState)
    }

    /** Forgets the persisted WIP entirely (e.g. after a successful export). */
    fun forgetWip() {
        sessionStore.clear()
        saveTargetStore.clear()
        pendingRestore = null
        restoreInFlight = null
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

    /**
     * OW-92 (R-EXPORT): the export waiting for its SAF destination — armed ONLY by the
     * S07 **Save** entry ([exportForSave]) and consumed by [onSaveTargetPicked]. The
     * share path never touches it (DR-8 decoupling: Share = ACTION_SEND, Save = SAF
     * CreateDocument — neither triggers the other).
     */
    var pendingSave: de.ii.pdfsigner.saveshare.SaveSharePayload? = null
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
        enterMode(AppMode.ExportShare)
    }

    fun onExportModeChange(mode: de.ii.pdfsigner.ui.chrome.ExportMode) {
        exportModeUi = mode
        // Re-derive the suggested name for the new mode (ExportNaming owns the shape).
        saveShare?.let { exportFileName = it.suggestedFileName(coreExportMode(mode)) }
    }

    /**
     * Share-out export (D-R1, DR-8 untangling): exports the CURRENT document state on
     * the background dispatcher and delivers the payload to the caller — which launches
     * the system share sheet ([shareIntentFor] → ACTION_SEND + application/pdf + the
     * T10 grant). BOTH share entries consume this (the S07 Share button and the S02
     * top-bar share icon). The share path NEVER detours through a SAF save: the
     * delivered build armed a pending CreateDocument save from the Share button (the
     * reported "Share saves" crossing); the SAF save leg stays a separate engine
     * capability ([de.ii.pdfsigner.saveshare.SaveShareEngine.createDocumentIntent],
     * pinned by the engine tier — SaveShareWitnessTest) that this path never arms.
     *
     * OW-93: the export name is the user-edited S07 sheet name ([exportFileName],
     * sanitized/`.pdf`-ensured by
     * [de.ii.pdfsigner.saveshare.ExportNaming.editedFileName]) whenever the sheet is
     * (or was last) open with an edit — the payload's suggested name (staged file +
     * chooser title) follows it. With NO sheet open (the S02 top-bar share entry has no
     * name editor; [exitToBrowse] clears the edit) the engine's ExportNaming suggestion
     * stays the export name — that entry's behaviour is unchanged.
     */
    fun exportForShare(onExportReady: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> Unit) {
        exportAsync({ it.withEditedName() }, onExportReady)
    }

    /**
     * OW-92 (R-EXPORT): the Save entry's export — the SAME background export as the
     * share leg, but the payload (EDITED name applied, OW-93) is armed as
     * [pendingSave] and handed to the caller to launch the SAF create-document picker
     * (`ActivityResultContracts.CreateDocument("application/pdf")`, launched with
     * `payload.suggestedFileName`). The returned Uri goes to [onSaveTargetPicked],
     * which writes the bytes through the engine's replace-truncation SAF write.
     * NEVER arms a share.
     */
    fun exportForSave(onExportReady: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> Unit) {
        exportAsync({ it.withEditedName() }) { payload ->
            pendingSave = payload
            onExportReady(payload)
        }
    }

    /**
     * The shared background export (the OW-46 discipline) with the name mapping applied
     * on delivery; a no-op when no document/engine is open (the entries no-op).
     */
    private fun exportAsync(
        nameFor: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> de.ii.pdfsigner.saveshare.SaveSharePayload,
        onExportReady: (de.ii.pdfsigner.saveshare.SaveSharePayload) -> Unit,
    ) {
        val engine = saveShare ?: return
        val state = docState ?: return
        val mode = coreExportMode(exportModeUi)
        exportExecutor.execute {
            val payload = try {
                engine.export(state, mode)
            } catch (e: Exception) {
                AppLog.w("AppGraph", "export_failed", e)
                mainHandler.post { exportWarnings = listOf("export_failed:${e.message}") }
                return@execute
            }
            mainHandler.post {
                exportWarnings = payload.warnings.map { it.describe() }
                onExportReady(nameFor(payload))
            }
        }
    }

    /**
     * The payload under the EDITED S07 name (OW-93). No sheet edit pending → the
     * engine's ExportNaming suggestion stays the export name (the S02 share entry).
     */
    private fun de.ii.pdfsigner.saveshare.SaveSharePayload.withEditedName():
        de.ii.pdfsigner.saveshare.SaveSharePayload =
        if (exportFileName.isBlank()) {
            this
        } else {
            copy(suggestedFileName = de.ii.pdfsigner.saveshare.ExportNaming.editedFileName(exportFileName))
        }

    /**
     * The SAF CreateDocument result: writes [pendingSave] to [target] through the
     * engine (replace-truncation `"wt"` write — T14 OW-75 semantics) and persists the
     * target for the session (OW-77). No share is armed by a save (DR-8).
     */
    fun onSaveTargetPicked(target: android.net.Uri?) {
        val engine = saveShare
        val payload = pendingSave
        val documentUri = openUriString
        pendingSave = null
        if (target == null || engine == null || payload == null || documentUri == null) return
        try {
            engine.save(target, payload)
            // SF-02: the target is persisted WITH its document (survives cold restart
            // only for the exact same URI); a bare target is never written again.
            saveTargetStore.save(documentUri, target.toString())
        } catch (e: Exception) {
            // Refuse + inform, never fake success (the honest-loss rule): logged
            // loudly; the armed state was consumed above, the sheet stays open AND
            // the refusal is SURFACED to the user through the S07 warning state (the
            // export_failed idiom, same dialog — P2 fix, review exec-0e1b0dfb:
            // previously only logged, an unwritable SAF target left the sheet silent).
            AppLog.w("AppGraph", "save_failed", e)
            exportWarnings = listOf("save_failed:${e.message}")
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
        // FR-16 Z3: the double-tap zoom toggle is a BROWSE gesture only; C4: no mode but Browse
        // may keep the chrome hidden (a sheet/dialog/IME/inking state always shows it).
        surface.onDoubleTap = null
        if (mode != AppMode.Browse) chromeHidden = false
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
                surface.onDoubleTap = ::handleBrowseDoubleTap
            }
        }
    }

    private fun exitAllModes() {
        surface.deactivatePen()
        surface.touchRouter = null
        surface.onSingleTap = null
        discardPlacementEdit() // FR-2: never leak a S04b draft across document switches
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
                // DR-4 (S04c): with a saved signature enter the REVIEW variant of the
                // capture sheet (saved ink + Capture new / Place on page) instead of
                // jumping straight into placement — re-capture stays reachable.
                captureRecapturing = false
                enterMode(AppMode.SignCapture)
            }
        }
    }

    fun enterMode(newMode: AppMode) {
        mode = newMode
        // ACC3 F1: the S02 master shows the Pen pill SELECTED while the pen is armed
        // (primaryContainer) — PenArmed carries the selection; every other mode
        // clears it (Browse preserves a caller-set tool, e.g. the armed Text pill).
        selectedTool = when (newMode) {
            AppMode.PenArmed -> DocumentTool.Pen
            AppMode.Browse -> selectedTool
            else -> null
        }
        if (newMode != AppMode.FreeText) freeTextDragPreview = null
        applyInputRegime()
    }

    fun exitToBrowse() {
        // FR-2: leaving S04b by ANY path (Back, Cancel, Done, Delete) discards the
        // controller's draft and the edit bookkeeping — Back therefore ROLLS BACK an
        // existing edit (the committed list was never mutated during the draft, so
        // the original placement survives at its index) and discards a new draft.
        discardPlacementEdit()
        fieldEditorDrafts.clear()
        editingField = null
        selectedTool = null
        // OW-93: the sheet's name edit lives ONLY while the sheet is open — S07 re-entry
        // re-derives the suggestion (enterExportShare); the S02 top-bar share keeps the
        // engine's ExportNaming suggestion, never a stale S07 edit.
        exportFileName = ""
        enterMode(AppMode.Browse)
    }

    /**
     * DR-12 (masters' back idiom) — ONE source for the top-bar back button and the
     * system BackHandler (the wiring registers it in [PdfSignerApp]):
     * - a sheet/armed mode → dismiss ([exitToBrowse]);
     * - an armed tool on the document → clear the tool;
     * - the open document (S02 browse) → close it back to S01
     *   ([releaseDocument] — the persisted WIP stays, D-F6);
     * - S01 (no document) → `null`: the system default (finish).
     *
     * The delivered build wired every screen's back to [exitToBrowse] — a no-op in
     * Browse, i.e. a dead back button on the document (DR-12).
     */
    fun backAction(): (() -> Unit)? = when {
        mode != AppMode.Browse -> ::exitToBrowse
        selectedTool != null -> ::exitToBrowse
        openState == OpenState.Opened -> ::releaseDocument
        else -> null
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
     * gesture pushed through the production [ink.StrokeBuilder] at the CURRENT pen
     * colour/thickness. The returned polygon is in preview-local dp (x 16..348,
     * y 0..54) for the :ui canvas.
     *
     * ACC3 F3 (binding): the schedule reproduces the MASTER's symmetric bulge —
     * 8.3/9.7/8.3 dp at sheet x 45/206/368, extents exactly 16..348 (the master's
     * wedge starts/ends flush; butt caps, no overshoot). The fast→slow→fast shape
     * of the previous schedule did not survive the EMA velocity filter (the filter
     * starts at touch-down speed 0, biasing the left end wide: measured 10/8/6.3).
     * The fix inverts the filter: a symmetric target profile of SMOOTHED speeds
     * (slow bulge in the middle, faster at the ends) is walked sample-by-sample and
     * each sample's dt follows from its geometric distance and the RAW speed the
     * EMA inversion demands — the front-loaded raw speeds compensate the touch-down
     * bias, so the FILTERED profile comes out symmetric. The touch-down width itself
     * (the pipeline's zero-speed width) is confined to the first ~1.5 dp by
     * clustering the first samples; the parameters below were verified against a
     * full pipeline simulation (thickness 8.34/9.69/8.22 at the probe points).
     */
    fun penVelocityPreviewPolygon(): List<Float> {
        val params = penPreviewInkParameters()
        val geometry = ink.StrokeBuilder.build(penVelocityPreviewSamples(params), params)
        return geometry.polygon.toList()
    }

    /**
     * FR-6: the S03 preview's ink parameters — the SAME expressive curve the wired
     * pen renders ([DocumentSurface.penInkParameters]: min 0.22 / max 1.90 / exponent
     * 1.5 / EMA 0.50), expressed in the preview's dp coordinate space: the wedge's
     * samples are dp, so the half-speed is the density-free 630 dp/s — the same
     * physical signing band (DR-6) the surface renders at 630 dp/s × density. Butt
     * caps: the master's wedge starts and ends flush at x 16/348 — the pipeline's
     * round caps would overshoot by half the end width. (1 pt = 1/72"; 1 dp = 1/160"
     * — the preview thickness in dp at the sheet scale.)
     */
    fun penPreviewInkParameters(): ink.InkParameters = ink.InkParameters(
        baseThickness = penThicknessPt * 160f / 72f,
        color = penColourArgb(),
        minWidthRatio = de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve.minWidthRatio,
        maxWidthRatio = de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve.maxWidthRatio,
        contrastExponent = de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve.contrastExponent,
        speedSmoothing = de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve.speedSmoothing,
        halfWidthSpeed = de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve.halfWidthSpeedDpPerSec,
        roundCaps = false,
    )

    /**
     * The preview's sample schedule (the ACC3 F3 symmetric-bulge inversion, kept):
     * the alpha of the EMA inversion is [params]'s [ink.InkParameters.speedSmoothing]
     * — the parameter object's own EMA, never a hardcoded constant (FR-6 witness).
     */
    internal fun penVelocityPreviewSamples(params: ink.InkParameters): List<ink.TouchSample> {
        val n = 40
        val speedMid = 110f // dp/s at the bulge (x 206)
        val speedEnd = 395f // dp/s near the ends (x 45/368)
        val alpha = params.speedSmoothing
        val samples = ArrayList<ink.TouchSample>(n)
        var tNanos = 0L
        var prevX = 0f
        var prevY = 0f
        var prevSmoothed = 0f
        for (i in 0 until n) {
            // Cluster the first samples: the touch-down point's width (zero speed =
            // widest) must not bleed into the measured profile.
            val x = if (i in 1..3) 16f + 0.75f * i else 16f + 332f * i / (n - 1f)
            val t = (x - 16f) / 332f
            val y = 46f * (1f - t)
            val target = if (i == 0) {
                0f // touch-down: the filter reports speed 0 regardless
            } else {
                speedMid + (speedEnd - speedMid) *
                    Math.pow(kotlin.math.abs(2f * t - 1f).toDouble(), 0.7).toFloat()
            }
            val raw = ((target - (1f - alpha) * prevSmoothed) / alpha).coerceAtLeast(0.001f)
            if (i > 0) {
                val d = kotlin.math.hypot(x - prevX, y - prevY)
                tNanos += (d / raw * 1_000_000_000f).toLong()
            }
            samples.add(ink.TouchSample(x = x, y = y, t = tNanos))
            prevX = x; prevY = y; prevSmoothed = target
        }
        return samples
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

    /**
     * S04c "Capture new" (DR-4): re-enter the classic capture flow — the sheet shows
     * the blank capture box; saving will REPLACE the stored signature.
     */
    fun startRecapture() {
        clearCapture()
        captureRecapturing = true
    }

    /**
     * S04c "Place on page": place the STORED signature (no capture round-trip).
     * FR-17: the placement is inserted at once — centred in the bottom third of the
     * current page, no page tap needed (see [beginPlacement]).
     */
    fun placeSavedSignature() {
        val sig = savedSignature ?: return
        beginPlacement(sig)
    }

    /** S04 "Place on page": capture → store → the S04b placement mode (FR-17: the
     * captured signature is placed at once, centred in the bottom third of the current
     * page — no page tap needed; see [beginPlacement]). */
    fun placeCapturedSignature() {
        val strokes = captureSurface.strokes
        if (strokes.isEmpty()) return
        val signature = SavedSignature.capture(strokes)
        signatureStore.save(signature) // one-signature invariant: save replaces
        savedSignature = signature
        captureRecapturing = false
        beginPlacement(signature)
    }

    /**
     * T13 test seam: enter placement with a given signature (capture needs real ink
     * input). FR-17: this is the pre-FR-17 TAP-to-insert entry — S04b opens with an
     * idle machine and the next page tap inserts
     * ([de.ii.pdfsigner.ui.document.signature.SignaturePlacementController.insertAt]);
     * the production "Place on page" entries ([placeSavedSignature] /
     * [placeCapturedSignature]) auto-place instead ([beginPlacement]).
     */
    internal fun beginPlacementForTesting(signature: SavedSignature) =
        enterPlacement(signature, autoPlace = false)

    /** R2 test seam (DR-4): put a stored signature live (the S04c review keys on it). */
    internal fun setSavedSignatureForTesting(signature: SavedSignature?) {
        savedSignature = signature
    }

    /**
     * The production "Place on page" commit step. FR-17 (client order 2026-12-04):
     * "When the user taps Sign and then 'Place on page', the signature shall appear
     * centered in the bottom third of the page — WITHOUT requiring the user to first
     * tap on the PDF." S04b opens with the signature ALREADY placed; the existing
     * S04b state (drag to move, pinch / corner handles to rescale, Delete / Done /
     * Cancel) then applies unchanged.
     */
    private fun beginPlacement(signature: SavedSignature) =
        enterPlacement(signature, autoPlace = true)

    /**
     * Opens S04b for [signature]. With [autoPlace] (production, FR-17) the signature
     * is inserted at once, centred in the bottom third of the current page — no page
     * tap. Without it (test seam) the machine stays idle and the next page tap inserts
     * (the pre-FR-17 entry, kept as the fallback for unknown page geometry).
     */
    private fun enterPlacement(signature: SavedSignature, autoPlace: Boolean) {
        // FR-2: a fresh placement session is a NEW draft — never an edit (defensive;
        // the edit bookkeeping is cleared on every SignPlace exit anyway).
        editingPlacementIndex = null
        editingPlacementOriginal = null
        placementController.use(signature)
        activePlacement = null
        // The readout page at commit time — read BEFORE the mode switch. This is the
        // centre-line page with the short-page aligned-stop hold (SurfaceTransform.currentPage),
        // so on a wide page at an aligned stop it is not necessarily the centre tap's page.
        val currentPage = surface.currentPage
        enterMode(AppMode.SignPlace)
        if (autoPlace) {
            // FR-17: the machine's one insert path (insertAuto → insertAt: scale 1.0,
            // own ink snapshot, MediaBox clamp) — the draft, the S04b frame/handles and
            // the eventual session write are those of a tapped placement. Without page
            // geometry for the page nothing is inserted and the tap insert stays
            // available (the machine is idle) — never a guess, never a crash.
            activePlacement = placementController.insertAuto(currentPage)
        }
    }

    /**
     * FR-2: discards the S04b draft (the controller's unfinalized placement) and the
     * edit bookkeeping — every exit from SignPlace runs through here (Done, Delete,
     * Cancel, Back), so the machine can never leak a stale draft into the next
     * session (a leftover `Phase.Placing` would block the next tap-insert).
     */
    private fun discardPlacementEdit() {
        if (placementController.phase is SignaturePlacementController.Phase.Placing) {
            placementController.deleteActive()
        }
        editingPlacementIndex = null
        editingPlacementOriginal = null
        activePlacement = null
    }

    /** S04b Done: finalize the active placement into the contract state.
     *
     * FR-2: while an EXISTING placement is re-edited (tap on a finalized signature →
     * S04b), Done REPLACES the committed list entry at its tracked index — the list
     * count and every other placement's index are preserved. A new draft still
     * appends. The finalized placement carries its OWN ink snapshot throughout
     * (FR-3: `copy` retains it — NEVER re-stamped on move/rescale).
     */
    fun finalizePlacement() {
        val placement = placementController.activePlacement
        if (placement != null) {
            val finalized = placementController.finalize()
            val editIndex = editingPlacementIndex
            if (editIndex != null && editIndex in signaturePlacements.indices) {
                signaturePlacements[editIndex] = finalized
            } else {
                signaturePlacements.add(finalized)
            }
            editingPlacementIndex = null
            editingPlacementOriginal = null
            rebuildDocState()
        }
        activePlacement = null
        exitToBrowse()
    }

    /** S04b Delete: discard the active placement.
     *
     * FR-2: while an EXISTING placement is re-edited, Delete removes exactly that
     * committed list entry — BY INDEX (value-based deletion would kill an arbitrary
     * one of two structurally identical placements). A new draft just discards (the
     * committed list is untouched).
     */
    fun deleteActivePlacement() {
        if (placementController.phase is SignaturePlacementController.Phase.Placing) {
            placementController.deleteActive()
        }
        val editIndex = editingPlacementIndex
        if (editIndex != null && editIndex in signaturePlacements.indices) {
            signaturePlacements.removeAt(editIndex)
            editingPlacementIndex = null
            editingPlacementOriginal = null
            rebuildDocState()
        }
        activePlacement = null
        exitToBrowse()
    }

    /**
     * FR-4 (semantics only; the visible Cancel button is the visual lane's): the
     * internal cancel path of a S04b session. A NEW draft is discarded (nothing was
     * committed); an EXISTING placement's edit is ROLLED BACK — the original
     * placement object is restored at its index (the list was never mutated during
     * the draft, so the document state is exactly what it was before the tap).
     */
    fun cancelPlacementEdit() {
        val editIndex = editingPlacementIndex
        val original = editingPlacementOriginal
        if (editIndex != null && original != null && editIndex in signaturePlacements.indices) {
            signaturePlacements[editIndex] = original
        }
        discardPlacementEdit()
        exitToBrowse()
    }

    /** The active placement's rendered bounds (overlay layout; null = none).
     *
     * FR-3: the bounds derive from the placement's OWN ink snapshot — the live saved
     * signature never participates (a recapture cannot move/resize a placed signature).
     */
    fun activePlacementBounds() = activePlacement?.let { placement ->
        placement.ink?.let { SignatureGeometry.placedBounds(it, placement) }
    }

    // ------------------------------------------------------------------ browse taps (D-F2 / D-F4)

    private fun handleBrowseTap(hit: PageHit): Boolean {
        // OW-88 (ACC ruling, binding): free-text items are hit-tested BEFORE anything
        // else — after Done a tap on a placed item RE-SELECTS it (the item stays
        // editable and draggable per the master's "placed and selected" state), and
        // with the Text tool armed the same tap selects the item instead of stacking
        // a NEW empty one on top. The hit rect is the SAME geometry the S06 frame
        // renders (one source, [freeTextFrameRectFor]) inflated by the handle slop.
        freeTextItemAt(hit)?.let { tapped ->
            selectFreeText(tapped)
            return true
        }
        // FR-1 (client 2026-12-01): a tap on a FINALIZED signature placement re-enters
        // S04b with THAT placement active — exactly like the tap-on-free-text
        // re-entry above. The hit order is binding: free texts FIRST (OW-88, above,
        // untouched), then the TOPMOST placement (the LAST list match — the list
        // order is the draw order), BEFORE tools/fields. The hit rect is the
        // placement's OWN ink-snapshot bounds ([SignatureGeometry.placedBounds] on
        // `placement.ink` — activePlacementBounds-style geometry) mapped through the
        // single transform (OW-9); an ink-less legacy placement has no bounds and is
        // never hit (fail-closed — it stays browse-only, warned, export-refused).
        hitPlacement(hit)?.let { (index, tappedPlacement) ->
            editPlacement(index, tappedPlacement)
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
        if (selectedTool == DocumentTool.Text) {
            placeFreeText(hit.page, hit.user)
            return true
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

    /**
     * OW-88 hit-order lookup: the TOPMOST free-text item under [hit] (the SAME geometry the
     * S06 frame renders, [freeTextFrameRectFor], inflated by the handle slop) — or null.
     * Pure lookup (no state change): shared by the Browse tap ([handleBrowseTap]) and the FR-16
     * double-tap guard ([handleBrowseDoubleTap]). The point maps through the single transform
     * (OW-9) — screen-pixel constants never enter the hit path (G1/G4).
     */
    private fun freeTextItemAt(hit: PageHit): FreeTextPlacement? {
        val transform = surface.surfaceTransform ?: return null
        if (freeTexts.isEmpty()) return null
        val (sx, sy) = transform.userToScreen(hit.page, hit.user)
        val slopPx = handleSlopPx()
        return freeTexts.lastOrNull { placement ->
            val rect = freeTextFrameRectFor(placement) ?: return@lastOrNull false
            sx >= rect.left - slopPx && sx <= rect.right + slopPx &&
                sy >= rect.top - slopPx && sy <= rect.bottom + slopPx
        }
    }

    // ------------------------------------------------------------------ FR-16 zoom + transient chrome (UX_FR16 §2/§3)

    /** Z5: the dock slider's zoom — percent of fit-width; the surface clamps it to the band (100–400). */
    fun zoomToPercent(percent: Int) {
        surface.setZoomPercent(percent)
    }

    /** Z5/Z6: the readout follows the ONE transform (pinch, slider, double-tap, document change → fit). */
    private fun syncZoomPercent() {
        val percent = surface.zoomPercent
        if (percent != zoomPercent) zoomPercent = percent
    }

    /**
     * C2/C4: the surface's two-pointer signal (> 100 ms active / settled) hides the chrome in
     * Browse ONLY — a sheet, a dialog, the IME or the pen never hides it. `false` always clears.
     */
    private fun onZoomGesture(active: Boolean) {
        chromeHidden = active && mode == AppMode.Browse
    }

    /**
     * Z3: double-tap toggles fit-width ↔ 200 % centred on the tap point — NEVER over a widget
     * or field (the hit order freitext → placement → field runs first; a hit is consumed without
     * zooming). In practice the first tap already routed a field tap into its editor, which
     * clears the hook; the guard keeps that contract explicit (G1/G2 hit order unchanged).
     */
    private fun handleBrowseDoubleTap(hit: PageHit): Boolean {
        if (freeTextItemAt(hit) != null || hitPlacement(hit) != null || fieldAt(hit) != null) return true
        val (sx, sy) = surface.surfaceTransform?.userToScreen(hit.page, hit.user) ?: return false
        return surface.toggleZoomAt(sx, sy)
    }

    /**
     * FR-1: the tapped screen position's placement hit-test (pure lookup — no state
     * change). Returns the (index, placement) of the TOPMOST placement under the
     * tap — the LAST list match, the list order being the draw order — or null.
     * Bounds: the placement's OWN ink-snapshot rendered bounds in user space
     * ([SignatureGeometry.placedBounds]) with its four corners mapped through the
     * single transform (OW-9) into an axis-aligned screen rect (flip-safe). Only
     * placements on the tapped page participate; ink-less legacy placements have
     * no geometry and are never hit.
     */
    private fun hitPlacement(hit: PageHit): Pair<Int, SignaturePlacement>? {
        val transform = surface.surfaceTransform ?: return null
        val (sx, sy) = transform.userToScreen(hit.page, hit.user)
        var result: Pair<Int, SignaturePlacement>? = null
        signaturePlacements.forEachIndexed { index, placement ->
            if (placement.page != hit.page) return@forEachIndexed
            val ink = placement.ink ?: return@forEachIndexed // fail-closed: no ink, no hit
            val bounds = SignatureGeometry.placedBounds(ink, placement)
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (corner in listOf(
                PdfPoint(bounds.left, bounds.bottom),
                PdfPoint(bounds.right, bounds.bottom),
                PdfPoint(bounds.right, bounds.top),
                PdfPoint(bounds.left, bounds.top),
            )) {
                val (cx, cy) = transform.userToScreen(placement.page, corner)
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy
            }
            if (sx >= minX && sx <= maxX && sy >= minY && sy <= maxY) {
                result = index to placement // keep the LAST match: topmost wins
            }
        }
        return result
    }

    /**
     * FR-1/FR-2: re-seeds S04b from the tapped, ALREADY COMMITTED placement — the
     * controller's draft IS that placement (its OWN ink snapshot, FR-3 — never the
     * live store), and the edit bookkeeping ([editingPlacementIndex] /
     * [editingPlacementOriginal]) carries the committed list index + the original
     * object for Done-replace / Delete-by-index / Cancel-rollback.
     */
    private fun editPlacement(index: Int, placement: SignaturePlacement) {
        editingPlacementIndex = index
        editingPlacementOriginal = placement
        placementController.resume(placement)
        activePlacement = placement
        enterMode(AppMode.SignPlace)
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
                fieldEditorDrafts.clear()
                if (field.type == FormFieldType.TEXT) {
                    session?.document?.let { editingSizePt = formTextSizes.currentSizePt(it, field.qualifiedName, formsEngine) }
                }
                enterMode(AppMode.FieldEditor)
            }
        }
    }

    /** The current draft text of [field] (the committed value until the user edits). */
    fun fieldEditorText(field: FormField): String =
        fieldEditorDrafts[field.qualifiedName]
            ?: (fieldValues[field.qualifiedName] as? FieldValue.Text)?.text
            ?: ""

    /** Drafts a text edit (committed when the editor sheet's Done runs). */
    fun setFieldEditorText(field: FormField, text: String) {
        fieldEditorDrafts[field.qualifiedName] = text
    }

    /** S05 Done / dropdown / radio selection: apply the value through the engine. */
    fun applyFieldFill(qualifiedName: String, value: FieldValue) {
        val document = session?.document ?: return
        try {
            formsEngine.fill(document, qualifiedName, value, formTextSizes.retainedSizePt(qualifiedName))
        } catch (e: IllegalArgumentException) {
            AppLog.w("AppGraph", "fill_refused", e)
            return
        }
        fieldValues = fieldValues + (qualifiedName to value)
        rebuildDocState()
    }

    /** Commit only the active field; other drafts can never leak into the document. */
    fun commitFieldEditor() {
        val field = editingField ?: return exitToBrowse()
        if (field.type == FormFieldType.TEXT) {
            val draft = fieldEditorText(field)
            formTextSizes.retain(field.qualifiedName, editingSizePt)
            exportTextSizes = exportTextSizes + (field.qualifiedName to editingSizePt)
            applyFieldFill(field.qualifiedName, FieldValue.Text(draft))
        }
        exitToBrowse()
    }

    // ------------------------------------------------------------------ free text (S06, D-F4)

    fun placeFreeText(page: Int, position: PdfPoint) {
        val engine = freeTextEngine ?: return
        val placement = engine.place(page, position)
        freeTexts.add(placement)
        selectFreeText(placement)
    }

    /**
     * OW-88 (ACC ruling): selects an existing item — re-opens the S06 editor + drag
     * regime over it (the master's "placed and selected" persistent state).
     */
    fun selectFreeText(placement: FreeTextPlacement) {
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
     * The item frame's geometry source (ACC3 F8 + OW-84): text/caption widths are
     * measured with the platform [android.graphics.Paint] at the same typefaces the
     * :ui frame renders (regular item text, `sans-serif-medium` 11 sp caption with
     * `labelSmall` letter spacing); the box then follows [FreeTextFrameGeometry] —
     * the SAME formula the S06 frame overlay renders. The previous heuristic
     * (w = len·size·0.55·scale + 16, h = 1.9·line) produced the 62×12 empty strip.
     */
    private val frameTextPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val frameCaptionPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        letterSpacing = 0.4f / 11f // M3 labelSmall: 0.4 sp at 11 sp
    }

    /** The caption string of the item frame (the SAME resource the :ui frame renders). */
    private fun freeTextCaption(item: de.ii.pdfsigner.core.FreeTextItem): String =
        try {
            appContext.getString(
                de.ii.pdfsigner.ui.R.string.ps_freetext_item_hint,
                item.fontSizePt.toInt(),
            )
        } catch (_: android.content.res.Resources.NotFoundException) {
            // Test sandbox without the merged resource table — the resource's exact
            // literal (kept in sync with ui/src/main/res/values/strings.xml).
            "${item.fontSizePt.toInt()} pt — drag to move"
        }

    /** The item's on-screen text em size in px (through the single transform). */
    fun freeTextItemTextPx(placement: FreeTextPlacement): Float? =
        surface.surfaceTransform?.let { placement.item.fontSizePt * it.scale }

    /**
     * FR-9 (S06 ghost defect round): the selected item's on-screen text style —
     * THE one style seam shared by the S06 FINAL item overlay (FreeTextFrameOverlay
     * renders it) and the PLACEMENT PREVIEW ghost ([freeTextPreviewState] carries
     * it): the master 17 sp item style scaled by the single transform
     * (`fontSizePt * scale` px → sp, converted ONCE) with the master's proportional
     * line height (22/17). The delivered ghost kept the DEFAULT 17 sp style while the
     * final overlay computed its own copy — the two flows (fresh tap-placement and
     * activated-existing) diverged in the rendered text size. `null` without a
     * transform (nothing renders yet).
     */
    fun freeTextStyleFor(placement: FreeTextPlacement): TextStyle? {
        val textPx = freeTextItemTextPx(placement) ?: return null
        val textSp = textPx / appContext.resources.displayMetrics.density
        return de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle.copy(
            fontSize = textSp.sp,
            lineHeight = (textSp * MASTER_TEXT_LINE_RATIO).sp,
        )
    }

    /**
     * The item frame's BASE rect in SCREEN px (no slop, no drag preview) — the one
     * geometry source: the S06 frame overlay renders this rect and the drag/tap hit
     * tests derive from it ([freeTextFrameRect] inflates it by the handle slop).
     */
    fun freeTextFrameRectFor(placement: FreeTextPlacement): RectF? {
        val transform = surface.surfaceTransform ?: return null
        val item = placement.item
        val density = appContext.resources.displayMetrics.density
        val (anchorX, baselineY) = transform.userToScreen(
            item.page,
            PdfPoint(item.position.x, item.position.y),
        )
        val textEmPx = item.fontSizePt * transform.scale
        frameTextPaint.textSize = textEmPx
        frameCaptionPaint.textSize = 11f * density
        val textWDp = if (item.text.isEmpty()) 0f else frameTextPaint.measureText(item.text) / density
        val captionWDp = frameCaptionPaint.measureText(freeTextCaption(item)) / density
        val textEmDp = textEmPx / density
        val wPx = FreeTextFrameGeometry.boxWidthDp(textWDp, captionWDp) * density
        val hPx = FreeTextFrameGeometry.boxHeightDp(textEmDp) * density
        val topPx = baselineY - FreeTextFrameGeometry.boxTopAboveBaselineDp(textEmDp) * density
        // FR-11 (reports/FR11_DIAG.md, Fr11JumpHarnessTest pin): the contract anchor
        // (FreeTextPlacement.position) is the TEXT's LEFT BASELINE, and both S06 renderers
        // inset their text by FreeTextFrameMetrics.contentPaddingStart (20dp) — so the frame
        // ORIGIN is the anchor minus that leading padding (frame.left + contentPaddingStart
        // × density == the text's left baseline). Vertical mapping unchanged (the diagnosis
        // rules the top edge sound).
        val leftPx = anchorX - FreeTextFrameMetrics.contentPaddingStart.value * density
        return RectF(leftPx, topPx, leftPx + wPx, topPx + hPx)
    }

    /**
     * FR-5 (S06_preview wiring): the placement-preview ghost's state while the S06
     * free-text editor is open — the SELECTED item's target rect + text + size,
     * derived from the ONE frame geometry seam ([freeTextFrameRectFor] plus the live
     * drag preview offset — the SAME geometry the final item overlay renders), so
     * the ghost's rect IS the final item's rect (the fidelity requirement: Done lands
     * the text exactly where the preview showed). `null` when nothing is selected
     * (the pre-FR-5 behaviour).
     */
    fun freeTextPreviewState(): de.ii.pdfsigner.ui.screens.FreeTextPreviewState? {
        val selected = selectedFreeText ?: return null
        val base = freeTextFrameRectFor(selected) ?: return null
        val drag = freeTextDragPreview ?: Offset.Zero
        val density = appContext.resources.displayMetrics.density
        return de.ii.pdfsigner.ui.screens.FreeTextPreviewState(
            offsetX = ((base.left + drag.x) / density).dp,
            offsetY = ((base.top + drag.y) / density).dp,
            width = (base.width() / density).dp,
            height = (base.height() / density).dp,
            text = selected.item.text,
            // The ghost mirrors the FINAL item frame (FreeTextItemFrame is fed the
            // item's own fontSizePt) — same caption, same source.
            sizePt = selected.item.fontSizePt.toInt(),
            // FR-9: the SHARED computed style — the same scaled style the final item
            // overlay renders (one seam: [freeTextStyleFor]).
            textStyle = freeTextStyleFor(selected),
        )
    }

    /** The drag/tap handle slop in px (the master's r 10 handle reaches outside the box). */
    private fun handleSlopPx(): Float =
        de.ii.pdfsigner.ui.theme.PdfSignerDimensions.HandleRadius.value *
            appContext.resources.displayMetrics.density

    /**
     * The selected item's frame in SCREEN pixels — the S06 drag hit area: the SAME
     * base geometry the frame overlay renders ([freeTextFrameRectFor], one source:
     * hit area and drawn frame cannot diverge — OW-84), inflated by the master's
     * handle radius (the top-left handle extends outside the frame box).
     */
    fun freeTextFrameRect(): RectF? {
        val selected = selectedFreeText ?: return null
        val rect = freeTextFrameRectFor(selected) ?: return null
        val slopPx = handleSlopPx()
        return RectF(
            rect.left - slopPx,
            rect.top - slopPx,
            rect.right + slopPx,
            rect.bottom + slopPx,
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
            // SF-02: persist the (current document, target) pair, never a bare target.
            saveTargetStore.save(uriString, target)
        } else {
            // Only this document's own stale record may be cleared; a foreign pair
            // (A while B is open) survives for a later A open.
            saveTargetStore.clearFor(uriString)
        }
    }

    /**
     * FR-3: committed placements whose ink snapshot could NOT be restored — legacy
     * (pre-FR-3) session placements with no saved signature available at restore.
     * The placements are PRESERVED (never dropped) but carry no ink: rendering draws
     * nothing for them, export REFUSES them (fail-closed, [saveShareFactory]) and this
     * count is the browse-time warning seam (the UI lane surfaces it; the recoverable
     * action is deleting the ghost placement or recapturing + replacing it).
     */
    var inklessPlacementCount: Int by mutableStateOf(0)
        private set

    /**
     * Cold-restart rehydration (Phase C): restores every input of the persisted WIP —
     * field values, ink, free texts and signature placements — into the live views.
     * Free-text defaults are RE-RESOLVED through the engine at the restored position
     * (honest evidence, never guessed); a differing restored size becomes the user
     * override via the engine's resize.
     *
     * FR-3 migration (binding): placements restored from a LEGACY session payload
     * (v1/v2 — geometry only, no ink snapshot) are snapshotted ONCE here from the
     * signature stored at restore time — the documented migration substitute, never a
     * per-render re-substitution. When no saved signature exists, the placement is
     * preserved without ink ([inklessPlacementCount] warns; export refuses). The next
     * save writes the snapshotted placements in the v3 payload (lazy upgrade).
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
        // FR-3: legacy placements (no own snapshot) get their ink snapshot ONCE from
        // the signature stored at restore time; without a stored signature they stay
        // ink-less (preserved + warned + export-refused, never silently re-stamped).
        val restored = doc.signaturePlacements.map { placement ->
            if (placement.ink != null) return@map placement
            val sig = savedSignature
                ?: return@map placement // ink-less legacy placement — preserved
            placement.copy(ink = sig.asPlacementInk())
        }
        inklessPlacementCount = restored.count { it.ink == null }
        signaturePlacements.addAll(restored)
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
