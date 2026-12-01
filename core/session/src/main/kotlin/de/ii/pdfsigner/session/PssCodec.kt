package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.PlacementInk
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.StoredSession
import de.ii.pdfsigner.core.Uri

/**
 * (De)serialization between [SessionState] and the version-carrying [StoredSession]
 * payload (D-F6-session). The payload holds the whole DocState shape: the document
 * reference (URI), the current page index, and all fill content in user space —
 * FieldValues, InkStrokes (with their baked-in velocity widths), FreeTextItems and
 * SignaturePlacements. Round-trip is byte-exact for floats (raw bit copy).
 */
interface SessionCodec {
    /** Serializes [state] into a [StoredSession] carrying [SessionState.schemaVersion]. */
    fun serialize(state: SessionState): StoredSession

    /**
     * Deserializes a [StoredSession] payload (assumed already migrated to the
     * version this build knows — the store owns the migration engine).
     * @throws SessionFormatException if the payload is truncated or malformed.
     */
    fun deserialize(stored: StoredSession): SessionState
}

/**
 * The PSSE codec ("PDF Signer Session Encoding"): a hand-rolled, dependency-free
 * minimal binary format. Chosen over kotlinx.serialization because the payload is a
 * closed, shallow tree of primitives/lists/maps (N2: no new runtime dependency, no
 * compiler plugin, offline-friendly; exact Float round-trip via raw bits;
 * length-prefixed UTF-8 strings need no escaping for arbitrary user text). Full
 * rationale in reports/T11.md.
 *
 * **Payload format version (OW-56, wallclock ruling 2026-11-30):** the payload is
 * versioned INSIDE the codec, independently of the envelope's schema version
 * ([SESSION_SCHEMA_VERSION] is NOT bumped). The current payload format is
 * [PssCodec.PSSE_PAYLOAD_VERSION]; a payload written in that format starts with the
 * marker "PSVF" + int32 payload version, which cannot collide with a legacy
 * (pre-family) payload — its first four bytes are a URI byte length, and a length
 * of `0x50535646` (~1.3 GB) is structurally impossible (refused as truncated, never
 * guessed). Legacy payloads decode through codec-internal migration branches. The
 * next save re-writes the payload in the current format (load-time migration, lazy
 * upgrade).
 *
 * **Payload history (explicit readers per version — FR-3):**
 * - v1 (pre-OW-55, no marker): free texts without `family`; signature placements
 *   are GEOMETRY-ONLY — they decode with `ink = null` (legacy). The app's restore
 *   path snapshots them ONCE from the then-stored signature (the binding FR-3
 *   migration); ink-less leftovers are preserved + warned + export-refused.
 * - v2 (OW-55): adds the marker + version prefix and the free-text `family`; the
 *   placement records are STILL geometry-only (`ink = null`, same legacy semantics).
 * - v3 (FR-3): every placement record carries its OWN ink snapshot — presence tag,
 *   then the full stroke set + natural bounds — so placements persist independent of
 *   the signature store (recapture cannot alter previously placed signatures).
 *
 * **Payload layout** (all integers big-endian):
 * ```
 * payload marker         : 4 bytes "PSVF" (v2+ only; absent = legacy v1)
 * payload version        : int32 = 3 (current format; v2/v1 historical)
 * documentUri            : string
 * pageCount              : int32
 * currentPage            : int32
 * fieldValues            : map  = int32 count, then count × (string name, value)
 * inkStrokes             : list = int32 count, then count × (int32 page,
 *                            int32 colorArgb, float baseWidth,
 *                            int32 pointCount, pointCount × (float x, float y, float width))
 * freeTexts              : list = int32 count, then count × (int32 page, string text,
 *                            float fontSizePt, float position.x, float position.y,
 *                            byte familyTag, [string family] — v2+ only;
 *                            familyTag 0 = null (unresolved), 1 = family follows.
 *                            v1 records have no familyTag — family = null.)
 * signaturePlacements    : list = int32 count, then count × (int32 page,
 *                            float position.x, float position.y, float scale,
 *                            float rotationDegrees,
 *                            byte inkTag, [ink] — v3 only;
 *                            inkTag 0 = no snapshot (legacy/ink-less),
 *                            inkTag 1 = int32 strokeCount, strokeCount × (int32 page,
 *                            int32 colorArgb, float baseWidth, int32 pointCount,
 *                            pointCount × (float x, float y, float width)),
 *                            float naturalLeft, naturalBottom, naturalTop,
 *                            float naturalRight.
 *                            v1/v2 records have no inkTag — ink = null.)
 * string                 = int32 UTF-8 byte length + UTF-8 bytes
 * value                  = tag byte (0=Text: string, 1=Checkbox: bool byte,
 *                            2=Radio: string, 3=Dropdown: string)
 * ```
 * The envelope around the payload (magic + schema version) is owned by
 * [SessionStoreImpl]; [StoredSession.schemaVersion] is the single version truth for
 * the envelope — the codec's own payload format version above is a separate,
 * codec-internal truth.
 */
class PssCodec : SessionCodec {

    override fun serialize(state: SessionState): StoredSession {
        val w = Sink()
        w.raw(PSSE_PAYLOAD_MARKER)
        w.int(PSSE_PAYLOAD_VERSION)
        w.string(state.documentUri.value)
        w.int(state.doc.pageCount)
        w.int(state.doc.currentPage)

        w.int(state.doc.fieldValues.size)
        for ((name, value) in state.doc.fieldValues) {
            w.string(name)
            writeValue(w, value)
        }

        w.int(state.doc.inkStrokes.size)
        for (s in state.doc.inkStrokes) {
            w.int(s.page)
            w.int(s.colorArgb)
            w.float(s.baseWidth)
            w.int(s.points.size)
            for (p in s.points) {
                w.float(p.x)
                w.float(p.y)
                w.float(p.width)
            }
        }

        w.int(state.doc.freeTexts.size)
        for (t in state.doc.freeTexts) {
            w.int(t.page)
            w.string(t.text)
            w.float(t.fontSizePt)
            w.float(t.position.x)
            w.float(t.position.y)
            val family = t.family // local copy: cross-module smart cast is impossible
            if (family == null) {
                w.byte(FAMILY_NULL)
            } else {
                w.byte(FAMILY_PRESENT)
                w.string(family)
            }
        }

        w.int(state.doc.signaturePlacements.size)
        for (p in state.doc.signaturePlacements) {
            w.int(p.page)
            w.float(p.position.x)
            w.float(p.position.y)
            w.float(p.scale)
            w.float(p.rotationDegrees)
            // FR-3 (v3): the placement's OWN ink snapshot persists with the placement
            // — a recapture of the single saved signature cannot alter it. Tag 0 =
            // no snapshot (legacy/ink-less placement, preserved honestly).
            val ink = p.ink
            if (ink == null) {
                w.byte(PLACEMENT_INK_ABSENT)
            } else {
                w.byte(PLACEMENT_INK_PRESENT)
                w.int(ink.strokes.size)
                for (s in ink.strokes) {
                    w.int(s.page)
                    w.int(s.colorArgb)
                    w.float(s.baseWidth)
                    w.int(s.points.size)
                    for (pt in s.points) {
                        w.float(pt.x)
                        w.float(pt.y)
                        w.float(pt.width)
                    }
                }
                w.float(ink.naturalBounds.left)
                w.float(ink.naturalBounds.bottom)
                w.float(ink.naturalBounds.top)
                w.float(ink.naturalBounds.right)
            }
        }

        return StoredSession(state.schemaVersion, w.bytes())
    }

    override fun deserialize(stored: StoredSession): SessionState {
        val r = Source(stored.payload)
        // Codec-internal migration branches (OW-56 + FR-3): a payload without the
        // marker is a LEGACY v1 payload (free texts without family, geometry-only
        // placements); a payload with the marker carries a payload version this codec
        // knows — v2 (family, geometry-only placements) or v3 (per-placement ink
        // snapshots). Newer/unknown formats are refused, never guessed.
        val payloadVersion: Int
        if (r.peekInt() != PSSE_PAYLOAD_MARKER_AS_INT) {
            payloadVersion = LEGACY_PAYLOAD_VERSION
        } else {
            r.int() // consume the marker
            payloadVersion = r.int()
            if (payloadVersion > PSSE_PAYLOAD_VERSION) {
                throw SessionFormatException(
                    "payload format version $payloadVersion is newer than this codec knows " +
                        "($PSSE_PAYLOAD_VERSION) — refusing to guess",
                )
            }
            if (payloadVersion < MIN_MARKED_PAYLOAD_VERSION) {
                throw SessionFormatException(
                    "payload format version $payloadVersion cannot follow the PSVF marker " +
                        "(v1 payloads are unmarked) — refusing to guess",
                )
            }
        }

        val documentUri = Uri(r.string())
        val pageCount = r.int()
        val currentPage = r.int()

        val fieldCount = r.nonNegativeCount("fieldValues")
        val fieldValues = LinkedHashMap<String, FieldValue>(fieldCount)
        repeat(fieldCount) {
            val name = r.string()
            fieldValues[name] = readValue(r)
        }

        val strokeCount = r.nonNegativeCount("inkStrokes")
        val inkStrokes = ArrayList<InkStroke>(strokeCount)
        repeat(strokeCount) {
            val page = r.int()
            val colorArgb = r.int()
            val baseWidth = r.float()
            val pointCount = r.nonNegativeCount("inkStroke.points")
            val points = ArrayList<StrokePoint>(pointCount)
            repeat(pointCount) {
                points.add(StrokePoint(r.float(), r.float(), r.float()))
            }
            inkStrokes.add(InkStroke(page, points, colorArgb, baseWidth))
        }

        val textCount = r.nonNegativeCount("freeTexts")
        val freeTexts = ArrayList<FreeTextItem>(textCount)
        repeat(textCount) {
            val page = r.int()
            val text = r.string()
            val fontSizePt = r.float()
            val position = PdfPoint(r.float(), r.float())
            // Legacy (pre-family) records carry no family bytes — null is the honest
            // decode; v2+ records carry a presence tag (+ string when present).
            val family = if (payloadVersion == LEGACY_PAYLOAD_VERSION) {
                null
            } else {
                when (val tag = r.byte()) {
                    FAMILY_NULL -> null
                    FAMILY_PRESENT -> r.string()
                    else -> throw SessionFormatException("unknown family tag $tag")
                }
            }
            freeTexts.add(FreeTextItem(page, text, fontSizePt, position, family))
        }

        val placementCount = r.nonNegativeCount("signaturePlacements")
        val placements = ArrayList<SignaturePlacement>(placementCount)
        repeat(placementCount) {
            val page = r.int()
            val position = PdfPoint(r.float(), r.float())
            val scale = r.float()
            val rotationDegrees = r.float()
            // FR-3: v1/v2 placement records are GEOMETRY-ONLY — they decode with
            // ink = null (the legacy state; the app's restore path snapshots them
            // ONCE from the then-stored signature). v3 records carry the placement's
            // OWN ink snapshot behind a presence tag.
            val ink = if (payloadVersion < PSSE_PAYLOAD_VERSION) {
                null
            } else {
                when (val tag = r.byte()) {
                    PLACEMENT_INK_ABSENT -> null
                    PLACEMENT_INK_PRESENT -> readPlacementInk(r)
                    else -> throw SessionFormatException("unknown placement ink tag $tag")
                }
            }
            placements.add(SignaturePlacement(page, position, scale, rotationDegrees, ink))
        }

        if (!r.atEnd()) {
            throw SessionFormatException("trailing bytes after payload: ${r.remaining} left")
        }

        return SessionState(
            schemaVersion = stored.schemaVersion,
            documentUri = documentUri,
            doc = DocState(
                pageCount = pageCount,
                currentPage = currentPage,
                fieldValues = fieldValues,
                inkStrokes = inkStrokes,
                freeTexts = freeTexts,
                signaturePlacements = placements,
            ),
        )
    }

    private fun writeValue(w: Sink, value: FieldValue) {
        when (value) {
            is FieldValue.Text -> {
                w.byte(TAG_TEXT)
                w.string(value.text)
            }
            is FieldValue.Checkbox -> {
                w.byte(TAG_CHECKBOX)
                w.boolean(value.checked)
            }
            is FieldValue.Radio -> {
                w.byte(TAG_RADIO)
                w.string(value.onValue)
            }
            is FieldValue.Dropdown -> {
                w.byte(TAG_DROPDOWN)
                w.string(value.option)
            }
        }
    }

    /** Reads one v3 placement ink snapshot: strokes + natural bounds (FR-3).
     *
     * Hardened like the signature store's payload: non-finite floats refused, empty
     * strokes refused, and the stored natural bounds must agree with the geometry's
     * own ink bounds (OW-1 is a derived property, never a free-form field).
     */
    private fun readPlacementInk(r: Source): PlacementInk {
        val strokeCount = r.nonNegativeCount("placementInk.strokes")
        if (strokeCount < 1) throw SessionFormatException("a placement ink snapshot needs at least one stroke")
        val strokes = ArrayList<InkStroke>(strokeCount)
        repeat(strokeCount) {
            val page = r.int()
            val colorArgb = r.int()
            val baseWidth = r.float()
            requireFinite(baseWidth, "placementInk baseWidth")
            val pointCount = r.nonNegativeCount("placementInk.points")
            if (pointCount < 2) throw SessionFormatException("placement ink stroke with fewer than 2 points")
            val points = ArrayList<StrokePoint>(pointCount)
            repeat(pointCount) {
                val x = r.float()
                val y = r.float()
                val width = r.float()
                requireFinite(x, "placementInk point x")
                requireFinite(y, "placementInk point y")
                requireFinite(width, "placementInk point width")
                points.add(StrokePoint(x, y, width))
            }
            strokes.add(InkStroke(page, points, colorArgb, baseWidth))
        }
        val bounds = PdfRect(
            left = r.float(),
            bottom = r.float(),
            top = r.float(),
            right = r.float(),
        )
        requireFinite(bounds.left, "placementInk naturalBounds.left")
        requireFinite(bounds.bottom, "placementInk naturalBounds.bottom")
        requireFinite(bounds.top, "placementInk naturalBounds.top")
        requireFinite(bounds.right, "placementInk naturalBounds.right")
        val ink = try {
            PlacementInk(strokes, bounds)
        } catch (e: IllegalArgumentException) {
            throw SessionFormatException(e.message ?: "invalid placement ink snapshot")
        }
        // OW-1 integrity (same discipline as the signature store payload): the
        // stored natural size must be the geometry's own ink extent.
        val recomputed = PlacementInk.inkBounds(strokes)
        if (kotlin.math.abs(recomputed.left - bounds.left) > NATURAL_BOUNDS_TOLERANCE ||
            kotlin.math.abs(recomputed.bottom - bounds.bottom) > NATURAL_BOUNDS_TOLERANCE ||
            kotlin.math.abs(recomputed.top - bounds.top) > NATURAL_BOUNDS_TOLERANCE ||
            kotlin.math.abs(recomputed.right - bounds.right) > NATURAL_BOUNDS_TOLERANCE
        ) {
            throw SessionFormatException(
                "stored placement ink natural bounds $bounds disagree with stroke geometry $recomputed",
            )
        }
        return ink
    }

    private fun requireFinite(value: Float, name: String) {
        if (!value.isFinite()) {
            throw SessionFormatException("non-finite $name: $value — refused, never decoded")
        }
    }

    private fun readValue(r: Source): FieldValue =
        when (val tag = r.byte()) {
            TAG_TEXT -> FieldValue.Text(r.string())
            TAG_CHECKBOX -> FieldValue.Checkbox(r.boolean())
            TAG_RADIO -> FieldValue.Radio(r.string())
            TAG_DROPDOWN -> FieldValue.Dropdown(r.string())
            else -> throw SessionFormatException("unknown FieldValue tag $tag")
        }

    private class Sink {
        private val buf = ArrayList<Byte>(256)

        fun bytes(): ByteArray = buf.toByteArray()

        fun byte(v: Int) {
            buf.add((v and 0xFF).toByte())
        }

        fun int(v: Int) {
            byte(v ushr 24)
            byte(v ushr 16)
            byte(v ushr 8)
            byte(v)
        }

        /** Writes a fixed 4-byte marker verbatim (payload-format detection). */
        fun raw(bytes: ByteArray) {
            for (x in bytes) buf.add(x)
        }

        /** Raw-bit copy: byte-exact float round-trip, including -0.0f and NaN payloads. */
        fun float(v: Float) = int(v.toRawBits())

        fun boolean(v: Boolean) = byte(if (v) 1 else 0)

        fun string(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            int(b.size)
            for (x in b) buf.add(x)
        }
    }

    private class Source(private val b: ByteArray) {
        var pos = 0
            private set

        val remaining: Int get() = b.size - pos

        fun atEnd(): Boolean = pos == b.size

        private fun need(n: Int) {
            if (remaining < n) {
                throw SessionFormatException("payload truncated at byte $pos (need $n, have $remaining)")
            }
        }

        fun byte(): Int {
            need(1)
            return b[pos++].toInt() and 0xFF
        }

        fun int(): Int {
            need(4)
            val v =
                ((b[pos].toInt() and 0xFF) shl 24) or
                    ((b[pos + 1].toInt() and 0xFF) shl 16) or
                    ((b[pos + 2].toInt() and 0xFF) shl 8) or
                    (b[pos + 3].toInt() and 0xFF)
            pos += 4
            return v
        }

        /** Reads the next 4 bytes as an int WITHOUT consuming them (format sniffing). */
        fun peekInt(): Int {
            need(4)
            return ((b[pos].toInt() and 0xFF) shl 24) or
                ((b[pos + 1].toInt() and 0xFF) shl 16) or
                ((b[pos + 2].toInt() and 0xFF) shl 8) or
                (b[pos + 3].toInt() and 0xFF)
        }

        fun float(): Float = Float.fromBits(int())

        fun boolean(): Boolean = byte() != 0

        fun string(): String {
            val n = int()
            // OW-48 (T13 reader hardening): a negative length must fail as a
            // SessionFormatException, never as a bare StringIndexOutOfBounds from the
            // String constructor (the user-facing corruption path is the sealed type).
            if (n < 0) throw SessionFormatException("negative string length $n at byte $pos")
            need(n)
            val s = String(b, pos, n, Charsets.UTF_8)
            pos += n
            return s
        }

        fun nonNegativeCount(what: String): Int {
            val n = int()
            if (n < 0) throw SessionFormatException("negative count $n for $what")
            // OW-49 (T13 reader hardening): every element consumes at least one byte,
            // so a count larger than the remaining payload can never be honest input —
            // refuse it instead of letting callers preallocate on a crafted file (OOM).
            if (n > remaining) {
                throw SessionFormatException("count $n for $what exceeds remaining $remaining bytes at byte $pos")
            }
            return n
        }
    }

    companion object {
        /** Legacy pre-family payload tag values (family = null on legacy decode). */
        const val FAMILY_NULL = 0
        const val FAMILY_PRESENT = 1

        /**
         * The codec-internal payload format version (OW-56): v2 adds the payload
         * marker + version prefix and the free-text `family` field; v3 (FR-3) adds
         * each signature placement's OWN ink snapshot. Independent of the envelope's
         * schema version — bumping THIS never touches
         * [de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION].
         */
        const val PSSE_PAYLOAD_VERSION = 3

        /** The lowest payload version that can follow the PSVF marker (v2, OW-56). */
        const val MIN_MARKED_PAYLOAD_VERSION = 2

        /** The pre-OW-55 legacy payload (no marker) — decoded by the v1 reader. */
        const val LEGACY_PAYLOAD_VERSION = 1

        /** FR-3 placement-record ink tags (v3): 0 = no snapshot, 1 = snapshot follows. */
        const val PLACEMENT_INK_ABSENT = 0
        const val PLACEMENT_INK_PRESENT = 1

        /** OW-1 natural-bounds integrity tolerance (mirrors the signature store). */
        private const val NATURAL_BOUNDS_TOLERANCE = 0.01f

        /** "PSVF" — PDF Signer payload format marker; absent on legacy (v1) payloads. */
        val PSSE_PAYLOAD_MARKER = byteArrayOf(0x50, 0x53, 0x56, 0x46)

        /** The marker as the int a legacy payload's first bytes can never be. */
        const val PSSE_PAYLOAD_MARKER_AS_INT = 0x50535646

        private const val TAG_TEXT = 0
        private const val TAG_CHECKBOX = 1
        private const val TAG_RADIO = 2
        private const val TAG_DROPDOWN = 3
    }
}
