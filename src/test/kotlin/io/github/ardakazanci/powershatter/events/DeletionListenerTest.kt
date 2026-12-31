package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.engine.ShatterKind
import java.awt.Rectangle

class DeletionListenerTest : BasePlatformTestCase() {
    private val deletions = mutableListOf<Deletion>()
    private val deleted get() = deletions.map { deletion -> deletion.glyphs.joinToString("") { it.text } }
    private var reports = 0
    private var opened: Editor? = null
    private var enabled = true
    private var turnedOff = emptySet<ShatterKind>()
    private var failure: Exception? = null

    override fun setUp() {
        super.setUp()
        val listener = DeletionListener({ enabled && it !in turnedOff }, { Rectangle(0, 0, 2000, 1000) }) { _, reported ->
            failure?.let { throw it }
            reports++
            deletions += reported
        }
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(listener, testRootDisposable)
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
            .subscribe(AnActionListener.TOPIC, listener)
    }

    override fun tearDown() {
        try {
            opened?.let(EditorFactory.getInstance()::releaseEditor)
        } finally {
            super.tearDown()
        }
    }

    /** The fixture's own editor has no kind, so show the document in a main editor too, as the IDE does. */
    private fun openFile(text: String) {
        myFixture.configureByText("a.txt", text)
        assertEquals(EditorKind.UNTYPED, myFixture.editor.editorKind)
        val factory = EditorFactory.getInstance()
        opened?.let(factory::releaseEditor)
        opened = factory.createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR).apply {
            caretModel.moveToOffset(myFixture.caretOffset)
        }
    }

    private fun press(action: String) = myFixture.performEditorAction(action)

    fun testLeavesOutKindsThatAreTurnedOff() {
        turnedOff = setOf(ShatterKind.LINE)
        openFile("one\ntwo<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        assertEquals(listOf("o"), deleted)
    }

    fun testReportsBackspaceAndDelete() {
        openFile("ab<caret>cd")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_EDITOR_DELETE)

        assertEquals(listOf("b", "c"), deleted)
        myFixture.checkResult("a<caret>d")
    }

    fun testReportsEveryCaret() {
        openFile("ab<caret>\ncd<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertSameElements(deleted, "b", "d")
        assertEquals(1, reports)
    }

    fun testReportsWordsSelectionsAndLines() {
        openFile("one two<caret> three")
        press(IdeActions.ACTION_EDITOR_DELETE_TO_WORD_START)
        assertEquals(listOf("two"), deleted)

        openFile("a<selection>b c<caret></selection>d")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        openFile("first\nsec<caret>ond\nthird")
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        myFixture.checkResult("first\nthi<caret>rd")
        assertEquals(listOf("two", "bc", "second"), deleted)
        assertEquals(listOf(ShatterKind.WORD, ShatterKind.SELECTION, ShatterKind.LINE), deletions.map { it.kind })
    }

    fun testCrackStartsAtTheCaret() {
        openFile("<selection>abcdef<caret></selection>")
        val end = myFixture.editor.offsetToPoint2D(6)
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertEquals(end.x, deletions.single().origin.x, 1.0)
    }

    fun testReadsOnlyVisibleTextOfALongSelection() {
        val lines = (1..5000).joinToString("\n") { "line number $it has some text" }
        openFile("<selection>$lines<caret></selection>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertEquals(ShatterKind.LINE, deletions.single().kind)
        val glyphs = deletions.single().glyphs
        assertTrue(glyphs.size in 100..240)
        assertTrue(glyphs.all { it.y < 1000 })
        assertTrue("The last visible lines are missing", glyphs.maxOf { it.y } > 1000 - 3 * glyphs[0].lineHeight)
        myFixture.checkResult("")
    }

    fun testReportsCharactersThatTakeTwoChars() {
        openFile("a\uD83D\uDE00<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertEquals(listOf("\uD83D\uDE00"), deleted)
    }

    fun testIgnoresOtherChanges() {
        openFile("abc<caret>")
        myFixture.type("d")
        WriteCommandAction.runWriteCommandAction(project) { myFixture.editor.document.deleteString(0, 1) }
        press(IdeActions.ACTION_UNDO)
        press(IdeActions.ACTION_UNDO)
        assertEmpty(deleted)
    }

    fun testIgnoresUndoAfterBackspace() {
        openFile("abc<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        press(IdeActions.ACTION_REDO)
        assertEquals(listOf("c"), deleted)
        myFixture.checkResult("ab")
    }

    fun testIgnoresEditorsThatAreNotForFiles() {
        myFixture.configureByText("a.txt", "abc<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertEmpty(deleted)
    }

    fun testDoesNothingWhenTurnedOff() {
        openFile("abc<caret>")
        enabled = false
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        enabled = true
        PowerSaveMode.setEnabled(true)
        try {
            press(IdeActions.ACTION_EDITOR_BACKSPACE)
        } finally {
            PowerSaveMode.setEnabled(false)
        }
        assertEmpty(deleted)
        myFixture.checkResult("a")
    }

    fun testBrokenEffectDoesNotStopDeletion() {
        openFile("abc<caret>")
        failure = IllegalStateException("broken effect")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        myFixture.checkResult("ab")
    }
}
