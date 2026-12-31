package io.github.ardakazanci.powershatter.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class InsertedTextTest {
    private fun ranges(vararg changes: Triple<Int, Int, Int>) =
        InsertedText().apply { changes.forEach { (offset, old, new) -> changed(offset, old, new) } }.ranges

    @Test
    fun `joins characters that come back one at a time`() {
        // Undoing Backspace three times, then undoing Delete three times.
        assertEquals(listOf(5..7), ranges(Triple(5, 0, 1), Triple(6, 0, 1), Triple(7, 0, 1)))
        assertEquals(listOf(5..7), ranges(Triple(5, 0, 1), Triple(5, 0, 1), Triple(5, 0, 1)))
    }

    @Test
    fun `earlier text moves when text is inserted before it`() {
        assertEquals(listOf(2..4, 13..13), ranges(Triple(10, 0, 1), Triple(2, 0, 3)))
    }

    @Test
    fun `text removed again is forgotten`() {
        assertEquals(listOf(3..5), ranges(Triple(3, 0, 5), Triple(4, 2, 0)))
        assertEquals(emptyList<IntRange>(), ranges(Triple(3, 0, 5), Triple(0, 10, 0)))
    }
}
