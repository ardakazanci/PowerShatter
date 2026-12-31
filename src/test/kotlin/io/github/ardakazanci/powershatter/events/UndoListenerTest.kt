package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.Restoration
import io.github.ardakazanci.powershatter.capture.captureGlyph
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.render.ShardSprites
import io.github.ardakazanci.powershatter.render.ShatterOverlay
import java.awt.Rectangle

class UndoListenerTest : BasePlatformTestCase() {
    private val restorations = mutableListOf<Restoration>()
    private val restored get() = restorations.map { restoration -> restoration.glyphs.joinToString("") { it.text } }
    private var enabled = true
    private lateinit var editor: Editor
    private lateinit var overlay: ShatterOverlay

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "")
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
        overlay = ShatterOverlay(editor, ShardSprites())

        val area = { _: Editor -> Rectangle(0, 0, 2000, 1000) }
        val undo = UndoListener({ enabled }, area) { shown, restoration ->
            assertSame(editor, shown)
            restorations += restoration
            overlay.assemble(restoration)
        }
        val deletions = DeletionListener({ enabled }, area) { _, deleted -> overlay.shatter(deleted) }
        val documents = EditorFactory.getInstance().eventMulticaster
        documents.addDocumentListener(object : DocumentListener {
            override fun beforeDocumentChange(event: DocumentEvent) = overlay.finishAssembly()
        }, testRootDisposable)
        documents.addDocumentListener(deletions, testRootDisposable)
        documents.addDocumentListener(undo, testRootDisposable)
        val actions = ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
        actions.subscribe(AnActionListener.TOPIC, deletions)
        actions.subscribe(AnActionListener.TOPIC, undo)
    }

    override fun tearDown() {
        try {
            overlay.dispose()
            EditorFactory.getInstance().releaseEditor(editor)
        } finally {
            super.tearDown()
        }
    }

    private fun setText(text: String) {
        myFixture.configureByText("a.txt", text)
        assertSame(editor.document, myFixture.editor.document)
    }

    private fun press(action: String) = myFixture.performEditorAction(action)

    private fun waitForTheEnd() {
        PlatformTestUtil.waitWithEventsDispatching("The effect is still running", { !overlay.isAnimating }, 5)
        assertEmpty(overlay.hidden)
        assertEmpty(editor.markupModel.allHighlighters)
    }

    fun testReportsDeletedTextThatComesBack() {
        setText("one two<caret> three")
        press(IdeActions.ACTION_EDITOR_DELETE_TO_WORD_START)
        assertEmpty(restorations)
        press(IdeActions.ACTION_UNDO)

        myFixture.checkResult("one two<caret> three")
        assertEquals(listOf("two"), restored)
        assertEquals(ShatterKind.SELECTION, restorations.single().kind)
        waitForTheEnd()
    }

    fun testReportsEveryCaretTogether() {
        setText("ab<caret>\ncd<caret>\nef<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        assertEquals(listOf("bdf"), restored)
        waitForTheEnd()
    }

    fun testReportsManyCharactersFromOneUndo() {
        // More than fifty changes make undo use bulk mode.
        val word = "abcdefghij".repeat(8)
        setText("$word<caret>")
        repeat(word.length) { press(IdeActions.ACTION_EDITOR_BACKSPACE) }
        myFixture.checkResult("")
        repeat(100) { if (myFixture.editor.document.textLength < word.length) press(IdeActions.ACTION_UNDO) }

        myFixture.checkResult("$word<caret>")
        assertEquals(word, restored.joinToString(""))
        waitForTheEnd()
    }

    fun testTextIsCorrectAndVisibleAfterRepeatedUndoAndRedo() {
        val text = "first line\n    second <caret>line\nthird line"
        setText(text)
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        val deleted = editor.document.text
        repeat(20) {
            press(IdeActions.ACTION_UNDO)
            assertEquals(text.replace("<caret>", ""), editor.document.text)
            assertNotEmpty(overlay.hidden)
            press(IdeActions.ACTION_REDO)
            assertEquals(deleted, editor.document.text)
            assertEmpty(overlay.hidden)
            assertEmpty(editor.markupModel.allHighlighters)
        }
        press(IdeActions.ACTION_UNDO)
        assertEquals(21, restorations.size)
        waitForTheEnd()
        assertEquals(text.replace("<caret>", ""), editor.document.text)
    }

    fun testCapturesRealColorsOfTextThatIsStillHidden() {
        setText("<selection>abc<caret></selection> def")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        assertNotEmpty(overlay.hidden)
        val glyph = captureGlyph(editor, 0, 1)!!
        assertEquals(editor.colorsScheme.defaultForeground, glyph.color)
    }

    fun testTypingEndsTheReturn() {
        setText("<selection>abc<caret></selection>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        assertNotEmpty(overlay.hidden)
        WriteCommandAction.runWriteCommandAction(project) { editor.document.insertString(0, "x") }
        assertEmpty(overlay.hidden)
        assertEmpty(editor.markupModel.allHighlighters)
    }

    fun testIgnoresUndoOfOtherChanges() {
        setText("abc<caret>")
        myFixture.type("d")
        press(IdeActions.ACTION_UNDO)
        WriteCommandAction.runWriteCommandAction(project) { editor.document.replaceString(0, 3, "renamed") }
        press(IdeActions.ACTION_UNDO)
        myFixture.checkResult("abc")
        assertEmpty(restorations)
    }

    fun testDoesNothingWhenTurnedOff() {
        setText("abc<caret>")
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        enabled = false
        press(IdeActions.ACTION_UNDO)
        myFixture.checkResult("abc")
        assertEmpty(restorations)
    }
}
