package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Rectangle

class TypingListenerTest : BasePlatformTestCase() {
    private val marks = mutableListOf<Vec>()
    private var enabled = true
    private lateinit var editor: Editor
    private val listener = TypingListener({ enabled }, { Rectangle(0, 0, 2000, 1000) }) { _, points -> marks += points }

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "ab c")
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
    }

    override fun tearDown() {
        try {
            EditorFactory.getInstance().releaseEditor(editor)
        } finally {
            super.tearDown()
        }
    }

    private fun typed(c: Char, offset: Int, where: Editor = editor) {
        where.caretModel.moveToOffset(offset)
        listener.afterEditorTyping(c, SimpleDataContext.getSimpleContext(CommonDataKeys.EDITOR, where))
    }

    fun testMarksTheMiddleOfTheTypedCharacter() {
        typed('b', 2)
        val left = editor.offsetToPoint2D(1).x
        val right = editor.offsetToPoint2D(2).x
        assertEquals(listOf(Vec((left + right) / 2, editor.lineHeight / 2.0)), marks)
    }

    fun testIgnoresBlanksOtherEditorsAndCharactersThatWereNotInserted() {
        typed(' ', 3)
        typed('x', 2)
        typed('a', 0)
        typed('b', 2, myFixture.editor)
        enabled = false
        typed('b', 2)
        assertEmpty(marks)
    }
}
