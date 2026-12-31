package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.capture.captureGlyph

class ShatterOverlayTest : BasePlatformTestCase() {
    private lateinit var overlay: ShatterOverlay

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "hello")
        overlay = ShatterOverlay(myFixture.editor, ShardSprites())
        Disposer.register(testRootDisposable, overlay)
    }

    fun testStopsTheTimerWhenPiecesAreGone() {
        assertFalse(overlay.isAnimating)
        overlay.shatter(captureGlyph(myFixture.editor, 0, 1)!!)
        assertTrue(overlay.isAnimating)
        PlatformTestUtil.waitWithEventsDispatching("The timer is still running", { !overlay.isAnimating }, 5)
    }

    fun testLetsTheMouseThrough() {
        overlay.setBounds(0, 0, 500, 500)
        assertFalse(overlay.contains(10, 10))
        assertNotSame(overlay, myFixture.editor.contentComponent.getComponentAt(10, 10))
    }

    fun testLeavesNothingBehindAfterDispose() {
        val content = myFixture.editor.contentComponent
        overlay.shatter(captureGlyph(myFixture.editor, 0, 1)!!)
        assertSame(content, overlay.parent)

        Disposer.dispose(overlay)
        assertNull(overlay.parent)
        assertFalse(overlay.isAnimating)
    }
}
