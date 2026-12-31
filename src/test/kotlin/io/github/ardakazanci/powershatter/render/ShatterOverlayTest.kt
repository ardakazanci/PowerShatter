package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.EditorTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.capture.captureGlyph
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Point
import java.awt.Rectangle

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
