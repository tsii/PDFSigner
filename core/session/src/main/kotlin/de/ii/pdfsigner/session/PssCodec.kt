package de.ii.pdfsigner.session

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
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
 * **Payload layout** (all integers big-endian):
 * ```
 * documentUri            : string
 * pageCount              : int32
 * currentPage            : int32
 * fieldValues            : map  = int32 count, then count × (string name, value)
 * inkStrokes             : list = int32 count, then count × (int32 page,
 *                            int32 colorArgb, float baseWidth,
 *                            int32 pointCount, pointCount × (float x, float y, float width))
 * freeTexts              : list = int32 count, then count × (int32 page, string text,
 *                            float fontSizePt, float position.x, float position.y)
 * signaturePlacements    : list = int32 count, then count × (int32 page,
 *                            float position.x, float position.y, float scale,
 *                            float rotationDegrees)
 * string                 = int32 UTF-8 byte length + UTF-8 bytes
 * value                  = tag byte (0=Text: string, 1=Checkbox: bool byte,
 *                            2=Radio: string, 3=Dropdown: string)
 * ```
 * The envelope around the payload (magic + schema version) is owned by
 * [SessionStoreImpl]; [StoredSession.schemaVersion] is the single version truth.
 */
class PssCodec : SessionCodec {

    override fun serialize(state: SessionState): StoredSession {
        val w = Sink()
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
        }

        w.int(state.doc.signaturePlacements.size)
        for (p in state.doc.signaturePlacements) {
            w.int(p.page)
            w.float(p.position.x)
            w.float(p.position.y)
            w.float(p.scale)
            w.float(p.rotationDegrees)
        }

        return StoredSession(state.schemaVersion, w.bytes())
    }

    override fun deserialize(stored: StoredSession): SessionState {
        val r = Source(stored.payload)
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
            freeTexts.add(FreeTextItem(page, text, fontSizePt, PdfPoint(r.float(), r.float())))
        }

        val placementCount = r.nonNegativeCount("signaturePlacements")
        val placements = ArrayList<SignaturePlacement>(placementCount)
        repeat(placementCount) {
            val page = r.int()
            val position = PdfPoint(r.float(), r.float())
            placements.add(SignaturePlacement(page, position, r.float(), r.float()))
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

        fun float(): Float = Float.fromBits(int())

        fun boolean(): Boolean = byte() != 0

        fun string(): String {
            val n = int()
            need(n)
            val s = String(b, pos, n, Charsets.UTF_8)
            pos += n
            return s
        }

        fun nonNegativeCount(what: String): Int {
            val n = int()
            if (n < 0) throw SessionFormatException("negative count $n for $what")
            return n
        }
    }

    private companion object {
        const val TAG_TEXT = 0
        const val TAG_CHECKBOX = 1
        const val TAG_RADIO = 2
        const val TAG_DROPDOWN = 3
    }
}
