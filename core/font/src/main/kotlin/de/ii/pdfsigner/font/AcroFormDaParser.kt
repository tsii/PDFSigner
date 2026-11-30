package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.DeclaredFont

/**
 * A colour operand parsed from an AcroForm `/DA` string (T6, stage 1 of D-F2-font).
 * Only the **non-stroking** fill operators `g` / `rg` / `k` are captured; stroking
 * variants (`G`/`RG`/`K`) are legal in a DA but do not colour filled text.
 */
sealed class DaColor {
    /** Gray fill via the `g` operator: `gray g`. */
    data class Gray(val gray: Float) : DaColor()

    /** RGB fill via the `rg` operator: `r g b rg`. */
    data class Rgb(val r: Float, val g: Float, val b: Float) : DaColor()

    /** CMYK fill via the `k` operator: `c m y k k`. */
    data class Cmyk(val c: Float, val m: Float, val y: Float, val k: Float) : DaColor()
}

/** A lenient-parse anomaly recorded while consuming a `/DA` string (evidence, T6). */
data class DaIssue(val detail: String) {
    override fun toString(): String = detail
}

/**
 * Result of parsing an AcroForm default-appearance (`/DA`) string (T6, stage 1 of
 * D-F2-font). All fields are evidence: what the field *declared*, not what a later
 * stage decided.
 *
 * Parsing is deliberately **lenient**: every anomaly is recorded in [issues] instead of
 * throwing, so a malformed DA never crashes resolution — the best-effort declaration
 * (or none) is handed to [DeclaredFontStage], which either resolves stage 1 or reports
 * a clean `Unresolved` for stage 2.
 *
 * @property fontName the `Tf` font **resource name** (e.g. `Helv` from `/Helv 10 Tf`),
 *           without the leading slash. Mapping the resource name to a rendered typeface
 *           via `/DR` is not stage-1 work; the declared name is carried through as-is.
 * @property sizePt the `Tf` size operand, verbatim. `null` = the DA declares no size;
 *           `0` (or negative) is the PDF auto-size marker and is *not* a usable size.
 * @property fillColor the last non-stroking colour operator applied (g/rg/k), if any.
 * @property operators the operators seen, in order (parse evidence).
 * @property issues anomalies found while parsing; empty = well-formed DA subset.
 */
data class DaParseResult(
    val fontName: String?,
    val sizePt: Float?,
    val fillColor: DaColor?,
    val operators: List<String>,
    val issues: List<DaIssue>,
) {
    /** True when the DA contained no anomalies (the consumed DA subset is well-formed). */
    val isWellFormed: Boolean get() = issues.isEmpty()

    /**
     * Bridge to the frozen contract: the [DeclaredFont] a [FontResolutionContext] carries.
     * `null` when the DA declares nothing usable at all (no `Tf` operator).
     */
    fun toDeclaredFont(): DeclaredFont? =
        if (fontName == null && sizePt == null) null else DeclaredFont(fontName, sizePt)
}

/**
 * Hand-written parser for the AcroForm default-appearance (`/DA`) string grammar —
 * stage 1 of the three-stage font resolution (duty D-F2-font).
 *
 * **No PDF engine dependency** (constraint of the T6 brief): the DA string is a
 * miniature content stream and is tokenized here by hand. Grammar consumed:
 *
 * - `Tf` — text-font operator: `/Name sizePt Tf` (later `Tf` wins);
 * - `g` / `rg` / `k` — non-stroking fill colours (gray / RGB / CMYK);
 * - comments (`%` to end of line) and the other common text-state operators
 *   (`BT`, `ET`, `q`, `Q`, `Tz`, `TL`, `Ts`, `Tc`, `Tw`, `Td`, `TD`, `Tm`, …) are
 *   consumed silently — they are legal in a DA but irrelevant to font resolution;
 * - anything else is recorded as a [DaIssue] and skipped (lenient, never throws).
 *
 * Stages 2 (surrounding text runs) and 3 (heuristic fallback) are NOT part of this
 * parser and remain deferred behind T2R/T4b/T3R (see reports/T6.md).
 */
object AcroFormDaParser {

    private const val WHITESPACE = " \t\r\n\u000C\u0000"
    private const val DELIMITERS = "$WHITESPACE()<>[]{}/%"
    private val NUMBER = Regex("^[+-]?(?:[0-9]+\\.?[0-9]*|\\.[0-9]+)$")

    /** Operators legal in a DA that this parser consumes without producing an issue. */
    private val KNOWN_NON_FONT_OPERATORS = setOf(
        "BT", "ET", "q", "Q",
        "Tz", "TL", "Ts", "Tc", "Tw", "Td", "TD", "Tm", "T*",
        "cs", "CS", "sc", "SC", "scn", "SCN",
        "G", "RG", "K", "re", "w", "J", "j", "M", "d", "ri", "i", "gs",
    )

    /**
     * Token types of the mini content-stream grammar. Operands accumulate in a
     * pending list until an operator (keyword) consumes them.
     */
    private sealed interface Token {
        /** A PDF name, e.g. `/Helv`; [value] has the leading slash removed. */
        data class Name(val value: String) : Token

        /** A valid PDF number operand. */
        data class Number(val value: Float) : Token

        /** A numeric-looking token that is not a valid PDF number, e.g. `1x`. */
        data class Malformed(val text: String) : Token
    }

    fun parse(da: String): DaParseResult {
        var fontName: String? = null
        var sizePt: Float? = null
        var fillColor: DaColor? = null
        var sawCompleteTf = false // OW-16: a malformed later Tf must not clobber a valid one
        val operators = mutableListOf<String>()
        val issues = mutableListOf<DaIssue>()
        val pending = mutableListOf<Token>()

        var i = 0
        while (i < da.length) {
            val c = da[i]
            when {
                c in WHITESPACE -> i++

                c == '%' -> { // comment to end of line — legal, skipped silently
                    while (i < da.length && da[i] != '\n' && da[i] != '\r') i++
                }

                c == '/' -> {
                    i++
                    val start = i
                    while (i < da.length && da[i] !in DELIMITERS) i++
                    val raw = da.substring(start, i)
                    if (raw.isEmpty()) {
                        issues += DaIssue("empty name token at offset ${start - 1}")
                    } else {
                        pending += Token.Name(unescapeName(raw))
                    }
                }

                c.isDigit() || c == '+' || c == '-' || c == '.' -> {
                    val start = i
                    while (i < da.length && (da[i].isDigit() || da[i] in "+-.")) i++
                    val text = da.substring(start, i)
                    pending += if (NUMBER.matches(text)) {
                        Token.Number(text.toFloat())
                    } else {
                        Token.Malformed(text)
                    }
                }

                c in "()<>[]{}" -> {
                    issues += DaIssue("unsupported token '${c}' at offset $i (skipped)")
                    i++
                }

                else -> {
                    val start = i
                    while (i < da.length && da[i] !in DELIMITERS) i++
                    val word = da.substring(start, i)
                    consumeKeyword(word, pending, issues)?.let { (name, size) ->
                        when {
                            // Complete declaration (name + size): last one wins.
                            name != null && size != null -> {
                                fontName = name
                                sizePt = size
                                sawCompleteTf = true
                            }
                            // Incomplete declaration BEFORE any complete one: harvest the
                            // name as the partial declaration (stage-2 partialFamily path,
                            // e.g. "/Helv Tf" = name without size).
                            !sawCompleteTf && name != null -> {
                                fontName = name
                                sizePt = null
                            }
                            // OW-16: an incomplete/malformed Tf AFTER a complete declaration
                            // records its issue (in applyTf) but does NOT clobber the
                            // earlier valid name/size — a bad fragment cannot destroy
                            // usable evidence.
                        }
                    }
                    if (word in KNOWN_NON_FONT_OPERATORS || word in FONT_COLOUR_OPERATORS ||
                        word == "Tf"
                    ) {
                        operators += word
                    }
                    when (word) {
                        in FONT_COLOUR_OPERATORS -> parseFillColour(word, pending, issues)?.let {
                            fillColor = it
                        }
                    }
                    pending.clear()
                }
            }
        }
        if (pending.isNotEmpty()) {
            issues += DaIssue(
                "trailing operand(s) without an operator: ${pending.joinToString(" ") { tokenText(it) }}"
            )
        }
        return DaParseResult(fontName, sizePt, fillColor, operators, issues)
    }

    /** Operators that set the non-stroking (text fill) colour. */
    private val FONT_COLOUR_OPERATORS = setOf("g", "rg", "k")

    /**
     * Applies a keyword: the `Tf` operator (font declaration) and the colour operators.
     * Returns the new `(fontName, sizePt)` when `Tf` was applied, else null.
     */
    private fun consumeKeyword(
        word: String,
        pending: List<Token>,
        issues: MutableList<DaIssue>,
    ): Pair<String?, Float?>? {
        var result: Pair<String?, Float?>? = null

        if (word == "Tf") {
            result = applyTf(pending, issues)
        } else if (word !in FONT_COLOUR_OPERATORS && word !in KNOWN_NON_FONT_OPERATORS) {
            issues += DaIssue(
                "unknown operator '$word' with ${pending.size} pending operand(s) (skipped)"
            )
        }
        return result
    }

    /** `Tf` grammar: exactly two operands — a font resource name and a size number. */
    private fun applyTf(pending: List<Token>, issues: MutableList<DaIssue>): Pair<String?, Float?>? {
        if (pending.size != 2) {
            issues += DaIssue("Tf expects 2 operands (/Name size), got ${pending.size}")
            // Still harvest a font name if the DA declares one (e.g. "/Helv Tf").
            val name = pending.filterIsInstance<Token.Name>().firstOrNull()?.value
            return if (name != null) Pair(name, null) else null
        }
        val name = pending[0] as? Token.Name
        val size = pending[1]
        when {
            name == null ->
                issues += DaIssue(
                    "Tf first operand must be a font resource name, got '${tokenText(pending[0])}'"
                )
            size is Token.Malformed ->
                issues += DaIssue("Tf size operand '${size.text}' is not a number")
            size !is Token.Number ->
                issues += DaIssue("Tf second operand must be the size, got a name")
        }
        return if (name != null && size is Token.Number) Pair(name.value, size.value) else {
            if (name != null) Pair(name.value, null) else null
        }
    }

    /** `g` / `rg` / `k` grammar: 1 / 3 / 4 numeric operands for the text fill colour. */
    private fun parseFillColour(word: String, pending: List<Token>, issues: MutableList<DaIssue>): DaColor? {
        val arity = when (word) {
            "g" -> 1; "rg" -> 3; else -> 4
        }
        val numbers = mutableListOf<Float>()
        for (token in pending) {
            if (token is Token.Number) numbers += token.value
            else issues += DaIssue("$word colour operand '${tokenText(token)}' is not a number")
        }
        if (numbers.size != arity) {
            issues += DaIssue("$word expects $arity operand(s), got ${numbers.size}")
            return null
        }
        return when (word) {
            "g" -> DaColor.Gray(numbers[0])
            "rg" -> DaColor.Rgb(numbers[0], numbers[1], numbers[2])
            else -> DaColor.Cmyk(numbers[0], numbers[1], numbers[2], numbers[3])
        }
    }

    /** Decodes PDF name `#xx` hex escapes (e.g. `A#20B` → `A B`). Rare, but cheap. */
    private fun unescapeName(raw: String): String =
        if ('#' !in raw) raw else Regex("#([0-9A-Fa-f]{2})").replace(raw) {
            it.groupValues[1].toInt(16).toChar().toString()
        }

    private fun tokenText(token: Token): String = when (token) {
        is Token.Name -> "/${token.value}"
        is Token.Number -> token.value.toString()
        is Token.Malformed -> token.text
    }
}
