package de.ii.pdfsigner.core

/**
 * Versioned session schema — save/load of work in progress so the user never loses
 * entered state through navigation or app suspension (D-F6-session).
 *
 * **Versioning rules (binding):**
 * - Every persisted payload carries its schema version.
 * - The current version is the single constant [SESSION_SCHEMA_VERSION].
 * - A payload with an older version is advanced step by step (n → n+1) through the
 *   registered [SessionMigration] hooks before it is deserialized.
 * - Forward-compatible reading of unknown *newer* versions is not supported; the
 *   implementation must refuse them rather than guess (no silent guessing).
 */
const val SESSION_SCHEMA_VERSION: Int = 1

/**
 * A persisted WIP session as loaded from storage: the payload bytes plus the schema
 * version they were written with. The concrete serialization format is owned by the
 * session lane; this contract keeps core dependency-free (no JSON/XML dependency, N2).
 */
class StoredSession(
    val schemaVersion: Int,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is StoredSession && other.schemaVersion == schemaVersion &&
            other.payload.contentEquals(payload)

    override fun hashCode(): Int = 31 * schemaVersion + payload.contentHashCode()
}

/**
 * The deserialized WIP session: which document was open and its whole [DocState].
 * Re-opened documents stay editable (D-F6-session).
 */
data class SessionState(
    val schemaVersion: Int,
    /** URI of the opened document, as originally handed in via SAF/share (D-F1-import). */
    val documentUri: Uri,
    val doc: DocState,
)

/**
 * One migration step of the session schema (D-F6-session): advances a
 * [StoredSession] from [fromVersion] to exactly [fromVersion] + 1.
 * The session lane registers one hook per historical schema bump and applies them
 * in order until [SESSION_SCHEMA_VERSION] is reached.
 */
interface SessionMigration {
    fun migrate(stored: StoredSession, fromVersion: Int): StoredSession
}

/**
 * Save/load of WIP sessions (D-F6-session). Implementations persist on-device
 * only (N4, N7 — no network, no cloud) and survive app restarts and
 * suspension/resume. Saving must be cheap enough to run on every state change
 * so the user never loses inputs.
 */
interface SessionStore {
    /** Persists the current WIP session under the current [SESSION_SCHEMA_VERSION]. */
    fun save(state: SessionState)

    /**
     * Loads the persisted WIP session, if any, applying [SessionMigration] hooks for
     * older schema versions. Returns null if nothing was persisted or the payload's
     * version is newer than [SESSION_SCHEMA_VERSION].
     */
    fun load(): SessionState?

    /** Forgets the persisted WIP (e.g. after successful export). */
    fun clear()
}
