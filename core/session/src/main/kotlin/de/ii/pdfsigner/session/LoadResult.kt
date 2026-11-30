package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.SessionState

/**
 * Non-conflating outcome of loading a persisted WIP session (OW-6, D-F6-session).
 *
 * The frozen contract's `SessionStore.load(): SessionState?` cannot distinguish
 * "nothing persisted" from "persisted by a NEWER schema version"; this sealed result
 * is the session lane's primary load API ([SessionStoreImpl.loadResult]) and must be
 * used by every caller that needs the distinction — e.g. T13 decides between
 * "re-open last WIP" and "refuse + tell the user the WIP is from a newer app
 * version" instead of silently wiping it. The frozen contract was left untouched;
 * see reports/T11.md for the flagged one-line alternative.
 */
sealed interface LoadResult {
    /**
     * A persisted session was found (and migrated up to the known version if
     * needed) and deserialized; [state] is editable WIP again (F5 re-open).
     */
    data class Loaded(val state: SessionState) : LoadResult

    /** Nothing persisted: first run, or after [de.ii.pdfsigner.core.SessionStore.clear]. */
    data object Empty : LoadResult

    /**
     * A persisted session exists, but its [schemaVersion] is NEWER than the version
     * this build knows. Refused, never guessed (forward-compatible reading of
     * unknown newer versions is explicitly unsupported, see `Session.kt`).
     */
    data class UnreadableVersion(val schemaVersion: Int) : LoadResult
}

/**
 * Persisted bytes exist but do not decode as a session (bad envelope, truncated or
 * corrupt payload). Refused, never guessed: the WIP is left untouched on storage so
 * the app may recover it after an update; the caller (T13) decides the UX policy.
 */
class SessionFormatException(message: String) : IllegalStateException(message)

/**
 * The migration chain violated the n → n+1 rule (OW-7): a step returned an
 * out-of-order version, a "declining" step mutated the payload, or no registered
 * step exists for a needed bump. Refused, never guessed.
 */
class SessionMigrationException(message: String) : IllegalStateException(message)
