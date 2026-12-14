package io.github.lingyun34.viewport

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.random.Random

class ViewportSpeechTest {
    @Test fun consecutiveScreens() {
        val delta = ScrollDelta()
        assertEquals(listOf("A quiet room", "Chapter two"), delta.advance(listOf("A quiet room", "Chapter two")))
        assertEquals(listOf("A new day"), delta.advance(listOf("Chapter two", "A new day")))
        assertTrue(delta.advance(listOf("Chapter two", "A new day")).isEmpty())
        assertEquals(listOf("A quiet room"), delta.advance(listOf("A quiet room")))
    }

    @Test fun preserveChangedPriceAndNegation() {
        val d = ScrollDelta()
        for (line in listOf("此商品可以退货，价格 100 元。", "此商品不可以退货，价格 100 元。", "此商品不可以退货，价格 110 元。")) {
            assertEquals(listOf(line), d.advance(listOf(line)))
        }
    }

    @Test fun thresholdAndShortRepeats() {
        for (n in 7..8) {
            val d = ScrollDelta()
            val shared = "a".repeat(n)
            d.advance(listOf("old$shared"))
            assertEquals(listOf(if (n == 8) "new" else shared + "new"), d.advance(listOf(shared + "new")))
        }
        val d = ScrollDelta()
        d.advance(listOf("短句"))
        assertTrue(d.advance(listOf("短句")).isEmpty())
        d.reset()
        assertEquals(listOf("短句"), d.advance(listOf("短句")))
        assertThrows(IllegalArgumentException::class.java) { ScrollDelta(0) }
    }

    @Test fun blankCaptureDoesNotReset() {
        val d = ScrollDelta()
        d.advance(listOf("Hello world"))
        assertTrue(d.advance(listOf("", "  ")).isEmpty())
        assertEquals(listOf("Next page"), d.advance(listOf("Hello world Next page")))
    }

    @Test fun whitespaceCanBeSignificant() {
        val d = ScrollDelta()
        d.advance(listOf("data base"))
        assertEquals(listOf("database"), d.advance(listOf("database")))
        val relaxed = ScrollDelta(ignoreWhitespace = true)
        relaxed.advance(listOf("one\u00A0two", "three"))
        assertEquals(listOf("Z  Q"), relaxed.advance(listOf("one two three Z  Q")))
    }

    @Test fun codePointThreshold() {
        val emoji = "🚲".repeat(4)
        val d = ScrollDelta(5)
        d.advance(listOf("night$emoji"))
        assertEquals(listOf(emoji + "day"), d.advance(listOf(emoji + "day")))
    }

    @Test fun compareWithNaiveOverlap() {
        val random = Random(927)
        val d = ScrollDelta(2)
        var prev = ""
        repeat(1500) {
            val s = buildString { repeat(random.nextInt(1, 26)) { append("abc"[random.nextInt(3)]) } }
            val size = (minOf(prev.length, s.length) downTo 2).firstOrNull {
                prev.endsWith(s.take(it))
            } ?: 0
            val expected = if (s == prev || size == s.length) emptyList() else listOf(s.drop(size))
            assertEquals(expected, d.advance(listOf(s)), "$prev -> $s")
            prev = s
        }
    }

    @Test fun offsetReadingAndReplay() {
        val d = ReadingCursor("alpha beta alpha")
        assertEquals(listOf(SpeechSlice(0, "alpha")), d.expose(0, 5))
        assertEquals(listOf(SpeechSlice(6, "beta")), d.expose(3, 10))
        assertTrue(d.expose(0, 5).isEmpty())
        assertEquals(listOf(SpeechSlice(11, "alpha")), d.expose(8, 16))
        d.reset(6)
        assertEquals(listOf(SpeechSlice(6, "beta")), d.expose(0, 10))
    }

    @Test fun visiblePortionOfQueue() {
        val slice = SpeechSlice(15, "读🚲完")
        assertNull(slice.visible(0, 15))
        assertNull(slice.visible(16, 17))
        assertEquals(SpeechSlice(18, "完"), slice.visible(17, 19))
        assertEquals(SpeechSlice(16, "🚲"), slice.visible(16, 18))
    }

    @Test fun boundaryExtendsLater() {
        val d = ReadingCursor("A🌙B", 2)
        assertEquals(listOf(SpeechSlice(0, "A")), d.expose(0, 2))
        assertEquals(1, d.frontier)
        assertEquals(listOf(SpeechSlice(1, "🌙"), SpeechSlice(3, "B")), d.expose(1, 4))
        d.reset(2)
        assertEquals(1, d.frontier)
        assertEquals(listOf(SpeechSlice(3, "B")), d.expose(2, 4))
    }

    @Test fun repeatedTextAroundImage() {
        val s = "twice\n\uFFFC\ntwice"
        assertEquals(listOf(SpeechSlice(0, "twice"), SpeechSlice(8, "twice")),
            ReadingCursor(s, Int.MAX_VALUE).expose(0, s.length))
    }

    @Test fun sentenceBoundaryAndDecimal() {
        val s = "123.45! Next item"
        assertEquals("123.45!", ReadingCursor(s, 9).expose(0, s.length).first().text)
        assertEquals("123.4", ReadingCursor(s, 5).expose(0, s.length).first().text)
    }

    @Test fun skipGapsAndRejectInvalidBounds() {
        val d = ReadingCursor("0123456789")
        assertEquals(listOf(SpeechSlice(5, "56")), d.expose(5, 7))
        assertTrue(d.expose(0, 5).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { d.expose(7, 5) }
        assertThrows(IllegalArgumentException::class.java) { d.expose(0, 11) }
        assertThrows(IllegalArgumentException::class.java) { d.reset(-1) }
        assertThrows(IllegalArgumentException::class.java) { ReadingCursor("a", 1) }
        assertThrows(IllegalArgumentException::class.java) { SpeechSlice(Int.MAX_VALUE, "x") }
    }

    @Test fun allSmallChunkSizesPreserveSource() {
        val source = "今天。🚲  3.14\n🚀Now!\uFFFC Another line.".repeat(6)
        val content = source.filterNot { it.isWhitespace() || it == '\uFFFC' }
        for (size in 2..36) {
            val chunks = ReadingCursor(source, size).expose(0, source.length)
            assertEquals(content, chunks.joinToString("") { it.text }.filterNot { it.isWhitespace() })
            for (chunk in chunks) {
                assertEquals(chunk.text, source.substring(chunk.start, chunk.end))
                assertTrue(chunk.text.length in 1..size)
                assertFalse(chunk.text.first().isLowSurrogate() || chunk.text.last().isHighSurrogate())
            }
        }
    }
}
