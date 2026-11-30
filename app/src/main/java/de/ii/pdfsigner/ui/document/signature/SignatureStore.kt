package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File

/**
 * Schema version of the **signature store payload** (D-F3-store).
 *
 * Follows the frozen session-schema versioning rules ([de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION]
 * KDoc, binding pattern for every persisted payload):
 * - every persisted payload carries its schema version (first int of the payload bytes,
 *   mirrored by [StoredSignature.schemaVersion]);
 * - a payload with an older version is advanced step by step (n → n+1) through the
 *   registered [SignatureStoreMigration] hooks before it is decoded;
 * - unknown **newer** versions are refused, never guessed ([LoadResult.RefusedNewerVersion]).
 *
 * The signature store is a separate persisted artefact from the WIP session (a saved
 * signature outlives the document it was drawn on — "save → new doc → insert"), with
 * its own version constant living the same rules.
 */
const val SIGNATURE_STORE_SCHEMA_VERSION: Int = 1

/**
 * The persisted single saved signature as read from storage: payload bytes plus the
 * schema version they were written with — mirrors [de.ii.pdfsigner.core.StoredSession].
 */
class StoredSignature(
    val schemaVersion: Int,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is StoredSignature && other.schemaVersion == schemaVersion &&
        other.payload.contentEquals(payload)

    override fun hashCode(): Int = 31 * schemaVersion + payload.contentHashCode()
}

/**
 * One migration step of the signature store schema, mirroring
 * [de.ii.pdfsigner.core.SessionMigration]: advances a [StoredSignature] from
 * [fromVersion] to exactly [fromVersion] + 1. The store enforces the +1 on the result
 * (OW-7 feed-forward: a migration that does not advance exactly one step is refused,
 * not silently applied).
 */
interface SignatureStoreMigration {
    val fromVersion: Int
    fun migrate(stored: StoredSignature): StoredSignature
}

/**
 * Outcome of [SignatureStore.load]. Deliberately NOT a bare nullable (OW-6
 * feed-forward: "empty" and "unreadable" must not conflate) — the session lane (T11)
 * is owed the same shape for its own store.
 */
sealed class LoadResult {
    /** A signature is stored and decoded under the current schema version. */
    data class Saved(val signature: SavedSignature) : LoadResult()

    /** Nothing is persisted. */
    object Empty : LoadResult()

    /** The payload's version is newer than [SIGNATURE_STORE_SCHEMA_VERSION] — refused. */
    data class RefusedNewerVersion(val version: Int) : LoadResult()

    /** The payload cannot be decoded under its version — refused, never guessed. */
    data class Unreadable(val reason: String) : LoadResult()
}

/**
 * On-device persistence of the **single saved signature** (D-F3-store, N4/N7 — no
 * network, no cloud). The store holds **at most one** signature: saving replaces any
 * previously saved one (the "save one signature" rule — enforced, not assumed).
 */
interface SignatureStore {
    /** Persists [signature] under [SIGNATURE_STORE_SCHEMA_VERSION], replacing any saved one. */
    fun save(signature: SavedSignature)

    /**
     * Loads the saved signature, if any, applying [SignatureStoreMigration] hooks for
     * older versions and refusing newer/corrupt payloads ([LoadResult]).
     */
    fun load(): LoadResult

    /** Forgets the saved signature (e.g. the user clears it). */
    fun clear()
}

/**
 * V1 payload codec: `DataOutput`-big-endian binary —
 * `int version · int strokeCount · per stroke { int page · int colorArgb · float
 * baseWidth · int pointCount · per point { float x · float y · float width } } ·
 * float naturalLeft · float naturalBottom · float naturalTop · float naturalRight`.
 *
 * Vector ink only (no bitmaps). The natural bounds are stored (they are the OW-1
 * natural size) and validated against the geometry on decode — a payload whose stored
 * natural size disagrees with its own stroke geometry is [LoadResult.Unreadable],
 * never silently re-derived.
 */
object SignaturePayloadCodec {

    /** Sanity caps against corrupt-file OOM (refuse, don't allocate). */
    private const val MAX_STROKES = 10_000
    private const val MAX_POINTS_PER_STROKE = 100_000

    fun encode(signature: SavedSignature): StoredSignature {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(SIGNATURE_STORE_SCHEMA_VERSION)
            out.writeInt(signature.strokes.size)
            for (stroke in signature.strokes) {
                requireFinite(stroke.baseWidth, "baseWidth")
                out.writeInt(stroke.page)
                out.writeInt(stroke.colorArgb)
                out.writeFloat(stroke.baseWidth)
                out.writeInt(stroke.points.size)
                for (pt in stroke.points) {
                    requireFinite(pt.x, "point x")
                    requireFinite(pt.y, "point y")
                    requireFinite(pt.width, "point width")
                    out.writeFloat(pt.x)
                    out.writeFloat(pt.y)
                    out.writeFloat(pt.width)
                }
            }
            requireFinite(signature.naturalBounds.left, "naturalBounds.left")
            requireFinite(signature.naturalBounds.bottom, "naturalBounds.bottom")
            requireFinite(signature.naturalBounds.top, "naturalBounds.top")
            requireFinite(signature.naturalBounds.right, "naturalBounds.right")
            out.writeFloat(signature.naturalBounds.left)
            out.writeFloat(signature.naturalBounds.bottom)
            out.writeFloat(signature.naturalBounds.top)
            out.writeFloat(signature.naturalBounds.right)
        }
        return StoredSignature(SIGNATURE_STORE_SCHEMA_VERSION, bytes.toByteArray())
    }

    /**
     * Decodes a [StoredSignature] that is already at [SIGNATURE_STORE_SCHEMA_VERSION].
     * Any structural inconsistency is thrown as [PayloadFormatException] — the store
     * converts it to [LoadResult.Unreadable].
     */
    @Throws(PayloadFormatException::class)
    fun decode(stored: StoredSignature): SavedSignature {
        if (stored.schemaVersion != SIGNATURE_STORE_SCHEMA_VERSION) {
            throw PayloadFormatException(
                "payload version ${stored.schemaVersion} != current $SIGNATURE_STORE_SCHEMA_VERSION",
            )
        }
        try {
            val input = DataInputStream(ByteArrayInputStream(stored.payload))
            val version = input.readInt()
            if (version != SIGNATURE_STORE_SCHEMA_VERSION) {
                throw PayloadFormatException(
                    "payload header version $version disagrees with schema version ${stored.schemaVersion}",
                )
            }
            val strokeCount = input.readInt()
            if (strokeCount < 1 || strokeCount > MAX_STROKES) {
                throw PayloadFormatException("implausible stroke count $strokeCount")
            }
            val strokes = ArrayList<InkStroke>(strokeCount)
            repeat(strokeCount) {
                val page = input.readInt()
                val colorArgb = input.readInt()
                val baseWidth = input.readFloat()
                requireFinite(baseWidth, "baseWidth")
                val pointCount = input.readInt()
                if (pointCount < 2 || pointCount > MAX_POINTS_PER_STROKE) {
                    throw PayloadFormatException("implausible point count $pointCount")
                }
                val points = ArrayList<StrokePoint>(pointCount)
                repeat(pointCount) {
                    val x = input.readFloat()
                    val y = input.readFloat()
                    val width = input.readFloat()
                    requireFinite(x, "point x")
                    requireFinite(y, "point y")
                    requireFinite(width, "point width")
                    points.add(StrokePoint(x, y, width))
                }
                strokes.add(
                    InkStroke(page = page, points = points, colorArgb = colorArgb, baseWidth = baseWidth),
                )
            }
            val bounds = PdfRect(
                left = input.readFloat(),
                bottom = input.readFloat(),
                top = input.readFloat(),
                right = input.readFloat(),
            )
            requireFinite(bounds.left, "naturalBounds.left")
            requireFinite(bounds.bottom, "naturalBounds.bottom")
            requireFinite(bounds.top, "naturalBounds.top")
            requireFinite(bounds.right, "naturalBounds.right")
            if (input.read() != -1) {
                throw PayloadFormatException("trailing bytes after payload")
            }
            val signature = SavedSignature(strokes, bounds)
            // Natural size integrity: the stored bounds must be the geometry's own ink
            // bounds (OW-1 is a derived property, not a free-form field).
            val recomputed = SignatureGeometry.inkBounds(strokes)
            if (kotlin.math.abs(recomputed.left - bounds.left) > BOUNDS_TOLERANCE ||
                kotlin.math.abs(recomputed.bottom - bounds.bottom) > BOUNDS_TOLERANCE ||
                kotlin.math.abs(recomputed.top - bounds.top) > BOUNDS_TOLERANCE ||
                kotlin.math.abs(recomputed.right - bounds.right) > BOUNDS_TOLERANCE
            ) {
                throw PayloadFormatException(
                    "stored natural bounds $bounds disagree with stroke geometry $recomputed",
                )
            }
            return signature
        } catch (e: EOFException) {
            throw PayloadFormatException("payload truncated", e)
        } catch (e: IllegalArgumentException) {
            // SavedSignature/InkStroke init rejections (empty strokes, degenerate bounds…)
            throw PayloadFormatException(e.message ?: "invalid signature payload", e)
        }
    }

    /** Reads just the payload header version (the first int), or null if too short. */
    fun headerVersion(payload: ByteArray): Int? =
        if (payload.size < 4) null
        else ((payload[0].toInt() and 0xFF) shl 24) or ((payload[1].toInt() and 0xFF) shl 16) or
            ((payload[2].toInt() and 0xFF) shl 8) or (payload[3].toInt() and 0xFF)

    private const val BOUNDS_TOLERANCE = 0.01f

    /**
     * P3-2 (RV-S T8): non-finite coordinates (NaN/±Inf) are refused, never persisted
     * or decoded — a NaN point otherwise survives decode whenever the remaining points
     * keep the bbox valid (NaN comparisons are always false, `inkBounds` would skip it).
     */
    private fun requireFinite(value: Float, name: String) {
        if (!value.isFinite()) {
            throw PayloadFormatException("non-finite $name: $value — refused, never persisted")
        }
    }
}

/** A structurally invalid payload — refused, never guessed. */
class PayloadFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * File-backed [SignatureStore] (D-F3-store): one file, one signature. The app layer
 * hands in a file under its private storage (e.g. `context.filesDir` child) — the store
 * itself stays pure JVM, no Android dependency. Saves are atomic (temp file + rename)
 * so a crash mid-save never destroys the previously saved signature.
 */
class FileSignatureStore(
    private val file: File,
    private val migrations: List<SignatureStoreMigration> = emptyList(),
) : SignatureStore {

    override fun save(signature: SavedSignature) {
        file.parentFile?.mkdirs()
        val stored = SignaturePayloadCodec.encode(signature)
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeBytes(stored.payload)
        if (!temp.renameTo(file)) {
            // Cross-device or locked rename fallback: plain overwrite.
            file.writeBytes(stored.payload)
            temp.delete()
        }
    }

    override fun load(): LoadResult {
        if (!file.exists()) return LoadResult.Empty
        val payload = file.readBytes()
        val version = SignaturePayloadCodec.headerVersion(payload)
            ?: return LoadResult.Unreadable("payload shorter than a version header")
        if (version > SIGNATURE_STORE_SCHEMA_VERSION) {
            return LoadResult.RefusedNewerVersion(version)
        }
        var stored = StoredSignature(version, payload)
        while (stored.schemaVersion < SIGNATURE_STORE_SCHEMA_VERSION) {
            val from = stored.schemaVersion
            val migration = migrations.firstOrNull { it.fromVersion == from }
                ?: return LoadResult.Unreadable(
                    "no migration registered from signature schema version $from",
                )
            val migrated = migration.migrate(stored)
            if (migrated.schemaVersion != from + 1) {
                return LoadResult.Unreadable(
                    "migration from $from produced version ${migrated.schemaVersion}, not ${from + 1}",
                )
            }
            stored = migrated
        }
        return try {
            LoadResult.Saved(SignaturePayloadCodec.decode(stored))
        } catch (e: PayloadFormatException) {
            LoadResult.Unreadable(e.message ?: "unreadable payload")
        }
    }

    override fun clear() {
        file.delete()
        File(file.parentFile, file.name + ".tmp").delete()
    }
}
