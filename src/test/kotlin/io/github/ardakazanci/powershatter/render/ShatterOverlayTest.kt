package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.capture.Restoration
import io.github.ardakazanci.powershatter.capture.captureGlyph
import io.github.ardakazanci.powershatter.capture.captureText
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Point
import java.awt.Rectangle
import java.awt.image.BufferedImage

class ShatterOverlayTest : BasePlatformTestCase() {
    private lateinit var overlay: ShatterOverlay

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "hello")
        overlay = ShatterOverlay(myFixture.editor, ShardSprites())
        Disposer.register(testRootDisposable, overlay)
    }

    private fun deletion(kind: ShatterKind) =
        Deletion(kind, listOf(captureGlyph(myFixture.editor, 0, 1)!!), Vec(0.0, 0.0), Rectangle(0, 0, 500, 500))

    fun testStopsTheTimerWhenPiecesAreGone() {
        assertFalse(overlay.isAnimating)
        overlay.shatter(listOf(deletion(ShatterKind.LINE)))
        assertTrue(overlay.isAnimating)
        PlatformTestUtil.waitWithEventsDispatching("The timer is still running", { !overlay.isAnimating }, 5)
    }

    fun testKeepsPiecesOnScreenWhenDeletingScrollsTheEditor() {
        EditorTestUtil.setEditorVisibleSize(myFixture.editor, 80, 20)
        val glyph = captureGlyph(myFixture.editor, 0, 1)!!.copy(y = 5040.0)
        overlay.shatter(listOf(Deletion(ShatterKind.LINE, listOf(glyph), Vec(0.0, 5040.0), Rectangle(0, 5000, 500, 400))))
        val visible = myFixture.editor.scrollingModel.visibleArea
        assertTrue(visible.contains(shardBounds(overlay.simulation)!!.run { Point(centerX.toInt(), centerY.toInt()) }))
    }

    private fun restoration() = Restoration(
        ShatterKind.SELECTION, captureText(myFixture.editor, 0, 5, Rectangle(0, 0, 500, 500), 100), Vec(0.0, 0.0),
    )

    private fun paintText(): List<Int> {
        val editor = myFixture.editor
        editor.contentComponent.setSize(200, 50)
        val image = BufferedImage(200, 50, BufferedImage.TYPE_INT_RGB)
        // Leave out the overlay, to see only what the editor draws.
        overlay.isVisible = false
        val g = image.createGraphics()
        editor.contentComponent.paint(g)
        g.dispose()
        overlay.isVisible = true
        return image.getRGB(0, 0, 200, 50, null, 0, 200).toList()
    }

    fun testHidesTheTextOnlyUntilThePiecesArrive() {
        val visible = paintText()
        assertTrue(visible.distinct().size > 2)
        overlay.assemble(restoration())
        assertEquals(1, overlay.hidden.size)
        assertTrue("The text still shows", paintText().distinct().size < visible.distinct().size)

        PlatformTestUtil.waitWithEventsDispatching("The text is still hidden", { overlay.hidden.isEmpty() }, 5)
        assertEquals(visible, paintText())
        assertEmpty(myFixture.editor.markupModel.allHighlighters)
    }

    fun testShowsTheTextWhenTheReturnIsCutShort() {
        overlay.assemble(restoration())
        overlay.finishAssembly()
        assertEmpty(myFixture.editor.markupModel.allHighlighters)
        assertTrue(overlay.simulation.isIdle)

        overlay.assemble(restoration())
        overlay.assemble(restoration())
        assertEquals(1, myFixture.editor.markupModel.allHighlighters.size)
        Disposer.dispose(overlay)
        assertEmpty(myFixture.editor.markupModel.allHighlighters)
    }

    fun testShowsTheTextWhenTheEffectFails() {
        val broken = restoration().run {
            // The last range is outside the document, so hiding fails halfway.
            Restoration(kind, glyphs + glyphs.last().copy(offset = 5000), origin)
        }
        overlay.assemble(broken)
        assertEmpty(overlay.hidden)
        assertEmpty(myFixture.editor.markupModel.allHighlighters)
    }

    fun testReducedMotionShowsWholeCharactersAndStillHidesTheText() {
        val look = Look(isReducedMotion = true)
        overlay.assemble(restoration(), look)
        assertEquals(5, overlay.simulation.shards.size)
        assertEquals(1, overlay.hidden.size)
        PlatformTestUtil.waitWithEventsDispatching("The effect is still running", { !overlay.isAnimating }, 5)
        assertEmpty(myFixture.editor.markupModel.allHighlighters)

        overlay.shatter(listOf(deletion(ShatterKind.LINE)), look)
        assertEquals(1, overlay.simulation.shards.size)
        assertTrue(overlay.simulation.cracks.isEmpty())
    }

    fun testManyCaretsShareThePieces() {
        val glyph = captureGlyph(myFixture.editor, 0, 1)!!
        val deletions = List(600) { Deletion(ShatterKind.CHARACTER, listOf(glyph), Vec(0.0, 0.0), Rectangle(0, 0, 500, 500)) }
        val budget = overlay.simulation.budget
        overlay.shatter(deletions)
        assertEquals(budget, overlay.simulation.shards.size)
    }

    fun testLetsTheMouseThrough() {
        overlay.setBounds(0, 0, 500, 500)
        assertFalse(overlay.contains(10, 10))
        assertNotSame(overlay, myFixture.editor.contentComponent.getComponentAt(10, 10))
    }

    fun testLeavesNothingBehindAfterDispose() {
        val content = myFixture.editor.contentComponent
        overlay.shatter(listOf(deletion(ShatterKind.LINE)))
        assertSame(content, overlay.parent)

        Disposer.dispose(overlay)
        assertNull(overlay.parent)
        assertFalse(overlay.isAnimating)
    }
}
