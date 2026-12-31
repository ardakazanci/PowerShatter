package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.engine.Look
import java.awt.image.BufferedImage

class ErrorCracksTest : BasePlatformTestCase() {
    private lateinit var editor: EditorEx
    private lateinit var cracks: ErrorCracks
    private var look = Look()

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "one\n    two two two two\nthree\n\n")
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR) as EditorEx
        editor.settings.isCaretRowShown = false
        editor.contentComponent.setSize(600, 300)
        cracks = ErrorCracks(editor) { look }
    }

    override fun tearDown() {
        try {
            Disposer.dispose(cracks)
            EditorFactory.getInstance().releaseEditor(editor)
        } finally {
            super.tearDown()
        }
    }

    private fun picture() = BufferedImage(600, 300, BufferedImage.TYPE_INT_RGB).also {
        val g = it.createGraphics()
        editor.contentComponent.paint(g)
        g.dispose()
    }

    /** The lines on which two pictures differ. */
    private fun changedLines(before: BufferedImage, after: BufferedImage): Set<Int> = buildSet {
        for (y in 0 until 300) if ((0 until 600).any { before.getRGB(it, y) != after.getRGB(it, y) }) add(y / editor.lineHeight)
    }

    private fun show() {
        cracks.show(editor.document.text.indexOf("two") + 5)
        cracks.advance(1.0)
    }

    fun testDrawsOnlyOnItsLineAndLeavesNoTrace() {
        val before = picture()
        show()
        assertEquals(setOf(1), changedLines(before, picture()))
        cracks.seal(cracks.open.single())
        repeat(5) {
            cracks.advance(0.25)
            assertEquals(setOf(1), changedLines(before, picture()))
        }
        repeat(4) { cracks.advance(0.25) }
        assertEmpty(changedLines(before, picture()))
    }

    fun testFollowsItsLineAndTheFontSize() {
        show()
        WriteCommandAction.runWriteCommandAction(project) { editor.document.insertString(0, "new\n") }
        editor.setFontSize(editor.colorsScheme.editorFontSize + 8)
        val after = picture()
        cracks.clear()
        assertEquals(setOf(2), changedLines(picture(), after))
    }

    fun testIsHiddenInsideAFold() {
        editor.foldingModel.runBatchFoldingOperation {
            editor.foldingModel.addFoldRegion(0, editor.document.text.indexOf("three"), "...")!!.isExpanded = false
        }
        val before = picture()
        show()
        assertEmpty(changedLines(before, picture()))
    }

    fun testNothingMovesWithReducedMotion() {
        look = Look(isReducedMotion = true)
        show()
        cracks.seal(cracks.open.single())
        cracks.advance(0.5)
        val first = picture()
        cracks.advance(0.2)
        assertEmpty(changedLines(first, picture()))
    }

    fun testIgnoresBlankLines() {
        cracks.show(editor.document.textLength)
        assertEmpty(cracks.open)
        assertFalse(cracks.isAnimating)
    }
}
