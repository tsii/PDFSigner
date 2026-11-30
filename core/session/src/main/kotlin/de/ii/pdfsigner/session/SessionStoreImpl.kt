package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionMigration
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SessionStore
import de.ii.pdfsigner.core.StoredSession

/**
 * The session lane's [SessionStore] engine (D-F6-session): a version-carrying
 * serialization ([PssCodec]) over an injectable byte sink ([SessionStorage]), plus
 * the migration runner that enforces the n → n+1 chain rule (OW-7).
 *
 * **Envelope layout** around the codec's payload (all integers big-endian):
 * `magic "PSSE" (4 bytes) | int32 schemaVersion | payload`.
 *
 * **Load semantics (OW-6):** the primary load API is [loadResult] — the sealed
 * [LoadResult] never conflates "empty" from "persisted by a newer schema version".
 * The frozen contract's [load] is kept as a legacy bridge that returns null for both
 * of those cases; T13 must call [loadResult] instead (flagged in reports/T11.md).
 *
 * **Migration semantics (OW-7):** hooks are probed in registration order; a hook
 * DECLINES a bump by returning the input unchanged (version AND payload must be
 * identical — a "decline" that mutates the payload is refused), and ACTS by
 * returning exactly `fromVersion + 1` — anything else (out-of-order, skipped
 * versions) is refused with [SessionMigrationException]. A needed bump with no
 * acting hook is refused too. Never guess.
 *
 * Everything here is pure JVM; the Android wiring (file location, lifecycle,
 * suspend/resume and cold process start ON DEVICE) is T13's app-seam task.
 *
 * @param storage on-device byte sink (T13 wires the file; [InMemorySessionStorage] for tests).
 * @param migrations one hook per historical schema bump, probed in registration order.
 * @param schemaVersion the target version; defaults to the frozen [SESSION_SCHEMA_VERSION]
 *   constant (test-only override for chain witnesses).
 */
class SessionStoreImpl(
    private val storage: SessionStorage,
    private val migrations: List<SessionMigration> = emptyList(),
    private val schemaVersion: Int = SESSION_SCHEMA_VERSION,
    private val codec: SessionCodec = PssCodec(),
) : SessionStore {

    override fun save(state: SessionState) {
        require(state.schemaVersion == schemaVersion) {
            "SessionState carries schemaVersion ${state.schemaVersion} but this store writes " +
                "$schemaVersion (no silent version rewriting — no guessing)"
        }
        storage.write(envelope(codec.serialize(state)))
    }

    /**
     * The non-conflating load (OW-6). Returns [LoadResult.Empty] when nothing is
     * persisted, [LoadResult.UnreadableVersion] when the persisted session is from a
     * newer schema (left untouched for a later app update to recover), and
     * [LoadResult.Loaded] with the migrated, deserialized WIP otherwise.
     *
     * @throws SessionFormatException persisted bytes exist but are corrupt/truncated
     *   (WIP left untouched — never wiped silently).
     * @throws SessionMigrationException the migration chain is broken or incomplete
     *   (OW-7; WIP left untouched).
     */
    fun loadResult(): LoadResult {
        val bytes = storage.read() ?: return LoadResult.Empty
        val stored = parseEnvelope(bytes)
        if (stored.schemaVersion > schemaVersion) {
            return LoadResult.UnreadableVersion(stored.schemaVersion)
        }
        val migrated = migrate(stored)
        return LoadResult.Loaded(codec.deserialize(migrated))
    }

    /**
     * Legacy bridge for the frozen contract's null-returning signature: null on
     * [LoadResult.Empty] AND [LoadResult.UnreadableVersion] — deliberately conflating
     * exactly what OW-6 forbids; kept only so the frozen interface is implementable.
     * Prefer [loadResult].
     */
    override fun load(): SessionState? =
        when (val result = loadResult()) {
            is LoadResult.Loaded -> result.state
            is LoadResult.Empty -> null
            is LoadResult.UnreadableVersion -> null
        }

    override fun clear() {
        storage.clear()
    }

    /**
     * Migration runner (OW-7): advances [input] step by step (n → n+1) until
     * [schemaVersion] is reached. See class KDoc for the decline/act/refuse rules.
     */
    private fun migrate(input: StoredSession): StoredSession {
        var current = input
        while (current.schemaVersion < schemaVersion) {
            val from = current.schemaVersion
            var stepped = false
            for (hook in migrations) {
                val result = hook.migrate(current, from)
                when (result.schemaVersion) {
                    from -> {
                        // Declined: must be a strict no-op, or the chain is lying.
                        if (result != current) {
                            throw SessionMigrationException(
                                "Migration hook declined version $from but mutated the payload " +
                                    "(refused: no silent payload changes)",
                            )
                        }
                    }
                    from + 1 -> {
                        // OW-7: exactly fromVersion + 1 per step.
                        current = result
                        stepped = true
                        break
                    }
                    else ->
                        throw SessionMigrationException(
                            "Migration for version $from must return version ${from + 1} " +
                                "(n→n+1, OW-7), got ${result.schemaVersion} — out-of-order refused",
                        )
                }
            }
            if (!stepped) {
                throw SessionMigrationException(
                    "No migration step advances schema version $from → ${from + 1} " +
                        "(chain incomplete; refusing to guess)",
                )
            }
        }
        return current
    }

    private fun envelope(stored: StoredSession): ByteArray {
        val payload = stored.payload
        val out = ByteArray(ENVELOPE_PREFIX + payload.size)
        MAGIC.copyInto(out, 0)
        val v = stored.schemaVersion
        out[4] = (v ushr 24).toByte()
        out[5] = (v ushr 16).toByte()
        out[6] = (v ushr 8).toByte()
        out[7] = v.toByte()
        payload.copyInto(out, ENVELOPE_PREFIX)
        return out
    }

    private fun parseEnvelope(bytes: ByteArray): StoredSession {
        if (bytes.size < ENVELOPE_PREFIX || !MAGIC.contentEquals(bytes.copyOfRange(0, 4))) {
            throw SessionFormatException("persisted bytes are not a PSSE session (bad magic/header)")
        }
        val version =
            ((bytes[4].toInt() and 0xFF) shl 24) or
                ((bytes[5].toInt() and 0xFF) shl 16) or
                ((bytes[6].toInt() and 0xFF) shl 8) or
                (bytes[7].toInt() and 0xFF)
        if (version < 1) {
            throw SessionFormatException("schema version $version < 1 in persisted session")
        }
        return StoredSession(version, bytes.copyOfRange(ENVELOPE_PREFIX, bytes.size))
    }

    private companion object {
        /** "PSSE" — PDF Signer Session Encoding. */
        val MAGIC = byteArrayOf(0x50, 0x53, 0x53, 0x45)
        const val ENVELOPE_PREFIX = 8
    }
}
