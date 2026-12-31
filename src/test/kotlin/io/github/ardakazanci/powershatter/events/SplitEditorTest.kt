package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.render.ShardSprites
import io.github.ardakazanci.powershatter.render.ShatterOverlay
import java.awt.Rectangle

/** The same file in two editors, as after splitting a tab. */
class SplitEditorTest : BasePlatformTestCase() {
    private lateinit var editors: List<EditorEx>
    private lateinit var overlays: Map<Editor, ShatterOverlay>
    private val shown = HashMap<Editor, List<CapturedGlyph>>()

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "one\ntwo\nthree <caret>\n")
        val factory = EditorFactory.getInstance()
        editors = List(2) { factory.createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR) as EditorEx }
        overlays = editors.associateWith { editor ->
            ShatterOverlay(editor, ShardSprites()).also { EditorUtil.disposeWithEditor(editor, it) }
        }
        val area = { _: Editor -> Rectangle(0, 0, 2000, 1000) }
        val deletions = DeletionListener({ true }, area) { editor, deleted ->
            shown[editor] = deleted.flatMap { it.glyphs }
            overlays.getValue(editor).shatter(deleted)
        }
        val undo = UndoListener({ true }, area) { editor, restored ->
            shown[editor] = restored.glyphs
            overlays.getValue(editor).assemble(restored)
        }
        val documents = factory.eventMulticaster
        documents.addDocumentListener(deletions, testRootDisposable)
        documents.addDocumentListener(undo, testRootDisposable)
        val actions = ApplicationManager.getApplication().messageBus.connect(testRootDisposable)
        actions.subscribe(AnActionListener.TOPIC, deletions)
        actions.subscribe(AnActionListener.TOPIC, undo)
    }

    override fun tearDown() {
        try {
            editors.filterNot { it.isDisposed }.forEach(EditorFactory.getInstance()::releaseEditor)
        } finally {
            super.tearDown()
        }
    }

    private fun press(action: String) = myFixture.performEditorAction(action)

    fun testEachEditorUsesItsOwnZoomAndFolding() {
        val (plain, changed) = editors
        changed.setFontSize(plain.colorsScheme.editorFontSize * 2)
        changed.foldingModel.runBatchFoldingOperation {
            changed.foldingModel.addFoldRegion(0, 7, "...")!!.isExpanded = false
        }
        for (action in listOf(IdeActions.ACTION_EDITOR_DELETE_LINE, IdeActions.ACTION_UNDO)) {
            press(action)
            assertEquals("three", shown.getValue(plain).joinToString("") { it.text })
            assertEquals("three", shown.getValue(changed).joinToString("") { it.text })
            assertEquals(2.0 * plain.lineHeight, shown.getValue(plain).first().y)
            assertEquals(1.0 * changed.lineHeight, shown.getValue(changed).first().y)
            assertTrue(shown.getValue(changed).first().width > 1.5 * shown.getValue(plain).first().width)
        }
    }

    fun testTextInsideAFoldIsLeftOut() {
        val (plain, folded) = editors
        folded.foldingModel.runBatchFoldingOperation {
            folded.foldingModel.addFoldRegion(8, 14, "...")!!.isExpanded = false
        }
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        assertEquals(setOf<Editor>(plain), shown.keys)
    }

    fun testClosingOneEditorLeavesTheOtherRunning() {
        press(IdeActions.ACTION_EDITOR_DELETE_LINE)
        press(IdeActions.ACTION_UNDO)
        val (closed, open) = editors
        val markup = closed.markupModel
        assertTrue(overlays.values.all { it.isAnimating && it.hidden.isNotEmpty() })
        EditorFactory.getInstance().releaseEditor(closed)

        assertFalse(overlays.getValue(closed).isAnimating)
        assertEmpty(markup.allHighlighters)
        assertTrue(overlays.getValue(open).isAnimating)
        PlatformTestUtil.waitWithEventsDispatching("Still running", { !overlays.getValue(open).isAnimating }, 5)
        assertEmpty(open.markupModel.allHighlighters)
    }
}
