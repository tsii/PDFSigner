package de.ii.pdfsigner.ui.app

/**
 * The document-open state machine of the app (D-F1-import, T13 wiring Phase A).
 *
 * One state drives the whole UI: S01 (empty / loading / failed) or S02 (opened).
 * The heavy open work (bytes + renderer construction) runs OFF the main thread
 * (OW-46); [Loading] is the masters' loading state (surface not yet usable).
 */
sealed interface OpenState {

    /** No document open — S01 (the "Open PDF" pill starts the SAF picker). */
    data object Empty : OpenState

    /** A document is opening on the background dispatcher — loading overlay shown. */
    data object Loading : OpenState

    /** A document is open — S02 with the real tiled surface attached. */
    data object Opened : OpenState

    /**
     * The last open failed; the failure is surfaced (error dialog per the masters'
     * error states) while S01 stays interactive so the user can pick another file.
     */
    data class Failed(val reason: Reason) : OpenState {

        /** Why the open failed — drives the message shown to the user. */
        enum class Reason {
            /** The file is gone or not grantable (not found / no stream / no access). */
            Missing,
            /** The file was readable but is not a usable PDF (corrupt / parse failure). */
            Corrupt,
        }
    }
}
