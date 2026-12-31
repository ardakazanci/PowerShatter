package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.DocumentUtil
import java.awt.Rectangle

/** Changes and editors that must not show any effect. */
class ExcludedChangesTest : BasePlatformTestCase() {
    private val effects = mutableListOf<String>()
    private val editors = mutableListOf<Editor>()
    private var area = Rectangle(0, 0, 2000, 1000)

    override fun setUp() {
        super.setUp()
        val visible = { _: Editor -> area }
        val deletions = DeletionListener({ true }, visible) { _, _ -> effects += "deletion" }
        val undo = UndoListener({ true }, visible) { _, _ -> effects += "undo" }
        val typing = TypingListener({ true }, visible) { _, _ -> effects += "typing" }
        val documents = EditorFactory.getInstance().eventMulticaster
        documents.addDocumentListener(deletions, testRootDisposable)
        documents.addDocumentListener(undo, testRootDisposable)
        val actions = ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
        listOf(deletions, undo, typing).forEach { actions.subscribe(AnActionListener.TOPIC, it) }
    }

    override fun tearDown() {
        try {
            editors.forEach(EditorFactory.getInstance()::releaseEditor)
        } finally {
            super.tearDown()
        }
    }

    private fun open(name: String, text: String, kind: EditorKind = EditorKind.MAIN_EDITOR, isViewer: Boolean = false): Editor {
        myFixture.configureByText(name, text)
        val document = myFixture.editor.document
        val factory = EditorFactory.getInstance()
        val editor = if (isViewer) factory.createViewer(document, project, kind) else factory.createEditor(document, project, kind)
        editors += editor
        return editor
    }

    private fun press(action: String) = myFixture.performEditorAction(action)

    /** Makes sure that a test which expects nothing would have noticed something. */
    private fun assertBackspaceWorks() {
        effects.clear()
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        assertEquals(listOf("deletion"), effects)
    }

    fun testReformatting() {
        open("a.xml", "<a>\n<b   x=\"1\"   y=\"2\"/><c/>\n         <d/><caret>\n</a>")
        val before = myFixture.editor.document.text
        press("ReformatCode")
        assertFalse(before == myFixture.editor.document.text)
        press(IdeActions.ACTION_UNDO)
        assertEquals(before, myFixture.editor.document.text)
        assertEmpty(effects)
        assertBackspaceWorks()
    }

    fun testRenaming() {
        open("a.xml", "<a><na<caret>me x=\"1\"></name></a>")
        myFixture.renameElementAtCaret("renamed")
        myFixture.checkResult("<a><renamed x=\"1\"></renamed></a>")
        press(IdeActions.ACTION_UNDO)
        assertEmpty(effects)
        assertBackspaceWorks()
    }

    fun testBulkChanges() {
        open("a.txt", "one two three<caret>")
        val document = myFixture.editor.document
        WriteCommandAction.runWriteCommandAction(project) {
            DocumentUtil.executeInBulk(document) { repeat(3) { document.deleteString(0, 1) } }
        }
        assertEmpty(effects)
        assertBackspaceWorks()
    }

    fun testReloadingFromDisk() {
        open("a.txt", "one two three<caret>")
        runWriteAction { VfsUtil.saveText(myFixture.file.virtualFile, "one") }
        assertEquals("one", myFixture.editor.document.text)
        assertEmpty(effects)
        assertBackspaceWorks()
    }

    fun testEditorsThatDoNotShowAnEditableFile() {
        for (kind in listOf(EditorKind.CONSOLE, EditorKind.DIFF, EditorKind.PREVIEW, EditorKind.UNTYPED)) open("a.txt", "abc<caret>", kind)
        open("a.txt", "abc<caret>", isViewer = true)
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        myFixture.type("d")
        assertEmpty(effects)

        for (editor in editors) service<ShatterService>().analyzed(editor, listOf(0))
        assertEmpty(editors.flatMap { it.markupModel.allHighlighters.toList() })
        open("a.txt", "abc<caret>")
        assertBackspaceWorks()
    }

    fun testLinesThatAreOffScreen() {
        open("a.txt", "first<caret>\n" + "line\n".repeat(200))
        area = Rectangle(0, 100 * myFixture.editor.lineHeight, 2000, 1000)
        press(IdeActions.ACTION_EDITOR_BACKSPACE)
        press(IdeActions.ACTION_UNDO)
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        assertEmpty(effects)
        area = Rectangle(0, 0, 2000, 1000)
        myFixture.editor.caretModel.moveToOffset(3)
        assertBackspaceWorks()
    }

    fun testPowerSaveMode() {
        val editor = open("a.txt", "abc<caret>")
        PowerSaveMode.setEnabled(true)
        try {
            press(IdeActions.ACTION_EDITOR_BACKSPACE)
            press(IdeActions.ACTION_UNDO)
            editor.caretModel.moveToOffset(3)
            myFixture.type("d")
            assertFalse(canTrustErrors(project))
        } finally {
            PowerSaveMode.setEnabled(false)
        }
        assertEmpty(effects)
        assertBackspaceWorks()
    }
}
