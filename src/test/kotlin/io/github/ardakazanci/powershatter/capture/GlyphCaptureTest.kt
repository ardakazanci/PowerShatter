package io.github.ardakazanci.powershatter.capture

import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.EditorCustomElementRenderer
import com.intellij.openapi.editor.Inlay
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.awt.Color
import java.awt.Font

class GlyphCaptureTest : BasePlatformTestCase() {
    private val editor get() = myFixture.editor

    private fun capture(offset: Int) = captureGlyph(editor, offset, offset + 1)

    fun testCapturesPositionAndSize() {
        myFixture.configureByText("a.txt", "first\n\tabc")
        val offset = editor.document.text.indexOf('b')
        val glyph = capture(offset)!!

        assertEquals("b", glyph.text)
        assertEquals(editor.offsetToPoint2D(offset).x, glyph.x)
        assertEquals(editor.lineHeight.toDouble(), glyph.y)
        assertEquals(editor.offsetToPoint2D(offset + 1).x - glyph.x, glyph.width)
        assertEquals(editor.colorsScheme.defaultForeground, glyph.color)
    }

    fun testIgnoresWhitespaceAndFoldedText() {
        myFixture.configureByText("a.txt", "a b\nhidden")
        assertNull(capture(1))
        assertNull(capture(3))

        assertNotNull(capture(5))
        editor.foldingModel.runBatchFoldingOperation {
            editor.foldingModel.addFoldRegion(4, 10, "...")!!.isExpanded = false
        }
        assertNull(capture(5))
    }

    fun testLeavesOutInlaysOnBothSides() {
        myFixture.configureByText("a.txt", "abc")
        val width = capture(1)!!.width
        val inlay = object : EditorCustomElementRenderer {
            override fun calcWidthInPixels(inlay: Inlay<*>) = 40
        }
        editor.inlayModel.addInlineElement(1, inlay)
        editor.inlayModel.addInlineElement(2, inlay)

        val glyph = capture(1)!!
        assertEquals(width, glyph.width, 0.01)
        assertEquals(capture(0)!!.width + 40, glyph.x, 0.01)
    }

    fun testUsesTheVisualLineOfSoftWrappedText() {
        myFixture.configureByText("a.txt", "aaaa bbbb cccc")
        assertTrue(EditorTestUtil.configureSoftWraps(editor, 6))

        val glyph = capture(5)!!
        assertEquals(editor.offsetToXY(5, true, false).y.toDouble(), glyph.y)
        assertTrue(glyph.y >= editor.lineHeight)
        // The last character before a wrap keeps its own line and width.
        val last = capture(8)!!
        assertEquals(glyph.y, last.y)
        assertEquals(glyph.width, last.width, 0.01)
    }

    fun testUsesSyntaxColorAndFontStyle() {
        myFixture.configureByText("a.xml", "<!-- note --><tag/>")
        val comment = editor.colorsScheme.getAttributes(DefaultLanguageHighlighterColors.BLOCK_COMMENT)
        val glyph = capture(6)!!
        assertEquals(comment.foregroundColor, glyph.color)
        assertEquals(comment.fontType, glyph.font.style)
    }

    fun testHighlightingFromAnalysisWinsOverSyntaxColor() {
        myFixture.configureByText("a.xml", "<tag/>")
        editor.markupModel.addRangeHighlighter(
            1, 4, HighlighterLayer.ADDITIONAL_SYNTAX,
            TextAttributes(Color.MAGENTA, null, null, null, Font.BOLD), HighlighterTargetArea.EXACT_RANGE,
        )
        val glyph = capture(2)!!
        assertEquals(Color.MAGENTA, glyph.color)
        assertEquals(Font.BOLD, glyph.font.style)
        assertFalse(Color.MAGENTA == capture(4)!!.color)
    }
}
