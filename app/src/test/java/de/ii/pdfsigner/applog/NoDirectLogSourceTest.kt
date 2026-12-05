package de.ii.pdfsigner.applog

import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * SF-06 source guard: app code must use [AppLog], never the platform logger directly.
 * Comments and literals are blanked before matching so documentation and diagnostic
 * text cannot create false positives. Line breaks are preserved for file:line reports.
 */
class NoDirectLogSourceTest {

    @Test
    fun `main sources contain no direct Android logging outside AppLog`() {
        val sourceRoot = findSourceRoot()
        val sourceFiles = sourceRoot.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .sortedBy { it.toRelativeString(sourceRoot) }
            .toList()

        check(sourceFiles.isNotEmpty()) { "No main sources found under ${sourceRoot.path}" }

        val violations = mutableListOf<String>()
        for (file in sourceFiles) {
            val relative = file.toRelativeString(sourceRoot).replace('\\', '/')
            if (relative == APP_LOG_PATH) continue

            val code = stripCommentsAndLiterals(file.readText())
            code.split('\n').forEachIndexed { index, line ->
                val kind = FORBIDDEN.firstOrNull { it.second.containsMatchIn(line) }?.first
                if (kind != null) violations += "$relative:${index + 1}: $kind"
            }
        }

        if (violations.isNotEmpty()) {
            fail(
                "Direct Android logging is only allowed in $APP_LOG_PATH:\n" +
                    violations.joinToString("\n"),
            )
        }
    }

    private fun findSourceRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".").absoluteFile
        return generateSequence(start) { it.parentFile }
            .flatMap { dir ->
                sequenceOf(File(dir, "app/src/main/java"), File(dir, "src/main/java"))
            }
            .firstOrNull { it.isDirectory }
            ?: error("app/src/main/java not found from ${start.path}")
    }

    private enum class LexState {
        CODE,
        LINE_COMMENT,
        BLOCK_COMMENT,
        STRING,
        CHAR,
        RAW_STRING,
    }

    /** Keeps source offsets and line numbers; replaces comments/literals with spaces. */
    private fun stripCommentsAndLiterals(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        var state = LexState.CODE
        var blockDepth = 0

        fun emitBlank(c: Char) {
            out.append(if (c == '\n' || c == '\r') c else ' ')
        }

        while (i < source.length) {
            val c = source[i]
            val hasNext = i + 1 < source.length
            val next = if (hasNext) source[i + 1] else '\u0000'
            when (state) {
                LexState.CODE -> when {
                    c == '/' && next == '/' -> {
                        out.append("  ")
                        i += 2
                        state = LexState.LINE_COMMENT
                    }
                    c == '/' && next == '*' -> {
                        out.append("  ")
                        i += 2
                        blockDepth = 1
                        state = LexState.BLOCK_COMMENT
                    }
                    c == '"' && source.startsWith(TRIPLE_QUOTE, i) -> {
                        out.append("   ")
                        i += 3
                        state = LexState.RAW_STRING
                    }
                    c == '"' -> {
                        out.append(' ')
                        i++
                        state = LexState.STRING
                    }
                    c == '\'' -> {
                        out.append(' ')
                        i++
                        state = LexState.CHAR
                    }
                    else -> {
                        out.append(c)
                        i++
                    }
                }

                LexState.LINE_COMMENT -> {
                    if (c == '\n' || c == '\r') {
                        out.append(c)
                        state = LexState.CODE
                    } else {
                        out.append(' ')
                    }
                    i++
                }

                LexState.BLOCK_COMMENT -> when {
                    c == '/' && next == '*' -> {
                        out.append("  ")
                        i += 2
                        blockDepth++
                    }
                    c == '*' && next == '/' -> {
                        out.append("  ")
                        i += 2
                        blockDepth--
                        if (blockDepth == 0) state = LexState.CODE
                    }
                    else -> {
                        emitBlank(c)
                        i++
                    }
                }

                LexState.STRING -> when {
                    c == '\\' && hasNext -> {
                        emitBlank(c)
                        emitBlank(next)
                        i += 2
                    }
                    c == '"' -> {
                        out.append(' ')
                        i++
                        state = LexState.CODE
                    }
                    else -> {
                        emitBlank(c)
                        i++
                    }
                }

                LexState.CHAR -> when {
                    c == '\\' && hasNext -> {
                        emitBlank(c)
                        emitBlank(next)
                        i += 2
                    }
                    c == '\'' -> {
                        out.append(' ')
                        i++
                        state = LexState.CODE
                    }
                    else -> {
                        emitBlank(c)
                        i++
                    }
                }

                LexState.RAW_STRING -> {
                    if (source.startsWith(TRIPLE_QUOTE, i)) {
                        out.append("   ")
                        i += 3
                        state = LexState.CODE
                    } else {
                        emitBlank(c)
                        i++
                    }
                }
            }
        }
        return out.toString()
    }

    private companion object {
        const val APP_LOG_PATH = "de/ii/pdfsigner/applog/AppLog.kt"
        const val TRIPLE_QUOTE = "\"\"\""

        val FORBIDDEN = listOf(
            "direct Log call" to Regex("""(?<![\w$])Log\.[vdiwe]\s*\("""),
            "android.util.Log import" to Regex("""^\s*import\s+android\.util\.Log\b"""),
            "android.util.Log reference" to Regex("""\bandroid\.util\.Log\b"""),
        )
    }
}
