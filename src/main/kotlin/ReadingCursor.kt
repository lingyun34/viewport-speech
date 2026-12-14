package io.github.lingyun34.viewport

/** A source-indexed speech fragment. End offsets are exclusive UTF-16 indices. */
data class SpeechSlice(val start: Int, val text: String) {
    init { require(start in 0..(Int.MAX_VALUE - text.length)) }
    val end: Int get() = start + text.length

    /** Keep only complete code points still inside the current viewport. */
    fun visible(from: Int, until: Int): SpeechSlice? {
        require(from >= 0 && until >= from)
        val a = text.nextBoundary((from - start).coerceIn(0, text.length))
        val b = text.previousBoundary((until - start).coerceIn(0, text.length))
        if (a >= b) return null
        val part = text.substring(a, b)
        return if (part.isBlank()) null else SpeechSlice(start + a, part)
    }
}

/** A forward-only cursor over an immutable document. A jump skips the gap. */
class ReadingCursor(
    private val document: String,
    private val maxUnits: Int = 96
) {
    init { require(maxUnits >= 2) { "maxUnits must fit a surrogate pair" } }

    var frontier: Int = 0
        private set

    /** Set the next unread position. A bookmark inside a surrogate pair rounds down. */
    fun reset(offset: Int = 0) {
        require(offset in 0..document.length)
        frontier = document.previousBoundary(offset)
    }

    /** Read newly exposed text in [from, until). Does not acknowledge audio playback. */
    fun expose(from: Int, until: Int): List<SpeechSlice> {
        require(from in 0..until && until <= document.length)
        val head = document.nextBoundary(maxOf(from, frontier))
        val tail = document.previousBoundary(until)
        if (head >= tail) return emptyList()
        val result = mutableListOf<SpeechSlice>()
        var pos = head
        while (pos < tail) {
            if (document[pos].isWhitespace() || document[pos] == OBJECT) {
                pos++
                continue
            }
            val limit = document.previousBoundary(pos + minOf(maxUnits, tail - pos))
            var stop = limit
            if (limit < tail && document[limit] != OBJECT) {
                // Prefer the last sentence break. Never break a decimal at its dot by choice.
                for (j in limit - 1 downTo pos) {
                    val c = document[j]
                    if (c in "。！？；!?;\n" || (c == '.' && !document[j + 1].isDigit())) {
                        stop = j + 1
                        break
                    }
                }
            }
            var i = pos
            while (i < stop && document[i] != OBJECT) i++
            val end = i
            while (i > pos && document[i - 1].isWhitespace()) i--
            result.add(SpeechSlice(pos, document.substring(pos, i)))
            pos = end
        }
        frontier = tail
        return result
    }
}

private const val OBJECT = '\uFFFC'

private fun String.insidePair(index: Int) =
    index in 1 until length && this[index - 1].isHighSurrogate() && this[index].isLowSurrogate()

private fun String.nextBoundary(index: Int) = if (insidePair(index)) index + 1 else index
private fun String.previousBoundary(index: Int) = if (insidePair(index)) index - 1 else index
