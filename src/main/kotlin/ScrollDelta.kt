package io.github.lingyun34.viewport

/**
 * Compare a screen of OCR lines with the preceding nonblank screen.
 * One instance per scrolling stream. Calls must be serialized.
 * Only a suffix of the previous screen may match a prefix of the new one.
 */
class ScrollDelta(
    private val minOverlap: Int = 8,
    private val ignoreWhitespace: Boolean = false
) {
    init { require(minOverlap > 0) { "minOverlap must be positive" } }

    private var previous = IntArray(0)

    fun reset() { previous = IntArray(0) }

    /** A blank capture is ignored. Returned lines retain their interior spacing. */
    fun advance(lines: List<String>): List<String> {
        val clean = lines.map(String::trim).filter(String::isNotEmpty)
        if (clean.isEmpty()) return emptyList()
        val screen = clean.joinToString("\n")
        val key = screen.codePoints().filter { !ignored(it) }.toArray()
        if (key.contentEquals(previous)) return emptyList()
        val overlap = sharedBoundary(previous, key)
        previous = key
        if (overlap < minOverlap) return clean
        var cut = 0
        var left = overlap
        while (left > 0) {
            val point = screen.codePointAt(cut)
            if (!ignored(point)) left--
            cut += Character.charCount(point)
        }
        return screen.substring(cut).lines().map(String::trim).filter(String::isNotEmpty)
    }

    private fun ignored(cp: Int) = ignoreWhitespace &&
        (Character.isWhitespace(cp) || Character.isSpaceChar(cp))

    // KMP prefix lengths. Search only the last pattern.size points of the old screen.
    private fun sharedBoundary(old: IntArray, pattern: IntArray): Int {
        val n = minOf(old.size, pattern.size)
        if (n < minOverlap) return 0
        val fail = IntArray(n)
        var match = 0
        for (i in 1 until n) {
            while (match > 0 && pattern[i] != pattern[match]) match = fail[match - 1]
            if (pattern[i] == pattern[match]) match++
            fail[i] = match
        }
        match = 0
        for (i in old.size - n until old.size) {
            while (match > 0 && old[i] != pattern[match]) match = fail[match - 1]
            if (old[i] == pattern[match]) match++
        }
        return match
    }
}
