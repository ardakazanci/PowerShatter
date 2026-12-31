package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class DeletionListenerTest : BasePlatformTestCase() {
    private val deleted = mutableListOf<String>()
    private var enabled = true
    private var failure: Exception? = null

    override fun setUp() {
        super.setUp()
        val listener = DeletionListener({ enabled }, { _, _ -> true }) { _, glyph ->
            failure?.let { throw it }
            deleted += glyph.text
        }
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(listener, testRootDisposable)
        ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
            .subscribe(AnActionListener.TOPIC, listener)
    }

    /** The fixture's own editor has no kind, so show the document in a main editor too, as the IDE does. */
    private fun openFile(text: String) {
        myFixture.configureByText("a.txt", text)
        assertEquals(EditorKind.UNTYPED, myFixture.editor.editorKind)
        val factory = EditorFactory.getInstance()
        val editor = factory.createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
        Disposer.register(testRootDisposable) { factory.releaseEditor(editor) }
    }

    private fun press(action: String) = myFixture.performEditorAction(action)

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
