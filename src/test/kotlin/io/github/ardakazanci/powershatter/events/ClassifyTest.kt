package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.actionSystem.IdeActions
import io.github.ardakazanci.powershatter.engine.ShatterKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassifyTest {
    @Test
    fun `the text decides for backspace`() {
        val backspace = IdeActions.ACTION_EDITOR_BACKSPACE
        assertEquals(ShatterKind.CHARACTER, classify(backspace, "a"))
        assertEquals(ShatterKind.CHARACTER, classify(backspace, "\uD83D\uDE00"))
        assertEquals(ShatterKind.SELECTION, classify(backspace, "ab"))
        assertEquals(ShatterKind.LINE, classify(backspace, "a\nb"))
    }

    @Test
    fun `the action decides for words and lines`() {
        assertEquals(ShatterKind.WORD, classify(IdeActions.ACTION_EDITOR_DELETE_TO_WORD_START, "word"))
        assertEquals(ShatterKind.LINE, classify(IdeActions.ACTION_EDITOR_DELETE_LINE, "the last line"))
    }

    @Test
    fun `blank text has nothing to break`() {
        assertNull(classify(IdeActions.ACTION_EDITOR_BACKSPACE, "\n    "))
        assertNull(classify(IdeActions.ACTION_EDITOR_DELETE_LINE, "\n"))
    }
}
