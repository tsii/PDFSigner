package de.ii.pdfsigner.session

/**
 * Minimal byte-sink abstraction the session store persists through (D-F6-session).
 *
 * The session module owns the serialization format and the version/migration engine;
 * WHERE the bytes live (app-private file, atomic-rename policy) and WHEN they are
 * written (Android lifecycle, suspend/resume, cold process start) is the T13 app-seam
 * wiring. Production implementations must be synchronous, on-device only (N4, N7)
 * and must make [write] all-or-nothing so a crash mid-save never destroys an older
 * good WIP. The store already serializes cheaply enough to run on every state
 * change (see SessionStoreImpl).
 */
interface SessionStorage {
    /** Replaces the persisted bytes atomically (all-or-nothing). */
    fun write(bytes: ByteArray)

    /**
     * The persisted bytes, or null if nothing was ever written (or the last
     * operation was [clear]). Must return the exact bytes last given to [write].
     */
    fun read(): ByteArray?

    /** Forgets the persisted WIP. Safe to call when nothing is persisted. */
    fun clear()
}

/**
 * In-memory [SessionStorage]: the unit-test seam and the cold-restart witness
 * (save with one store instance → [read] → load with a fresh instance).
 * Copies defensively in both directions so test mutations cannot alias.
 */
class InMemorySessionStorage : SessionStorage {
    private var bytes: ByteArray? = null

    override fun write(bytes: ByteArray) {
        this.bytes = bytes.copyOf()
    }

    override fun read(): ByteArray? = bytes?.copyOf()

    override fun clear() {
        bytes = null
    }
}
