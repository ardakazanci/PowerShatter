package io.github.ardakazanci.powershatter.capture

import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Vec

/** Text that undo put back. The pieces come together towards [origin]. */
class Restoration(val kind: ShatterKind, val glyphs: List<CapturedGlyph>, val origin: Vec)

/** Follows where inserted text ends up while several changes are applied one after another. */
class InsertedText {
    private val inserted = ArrayList<IntRange>()

    /** Offsets of the inserted text, in order. Text that touches is joined. */
    val ranges: List<IntRange> get() = inserted

    fun changed(offset: Int, oldLength: Int, newLength: Int) {
        val end = offset + oldLength
        val change = newLength - oldLength
        val moved = inserted.flatMap { range ->
            val before = range.first until minOf(range.last + 1, offset)
            val after = maxOf(range.first, end) + change..range.last + change
            listOf(before, after)
        }
        inserted.clear()
        for (range in (moved + listOf(offset until offset + newLength)).filterNot { it.isEmpty() }.sortedBy { it.first }) {
            val last = inserted.lastOrNull()
            if (last != null && last.last + 1 == range.first) inserted[inserted.lastIndex] = last.first..range.last
            else inserted += range
        }
    }
}
