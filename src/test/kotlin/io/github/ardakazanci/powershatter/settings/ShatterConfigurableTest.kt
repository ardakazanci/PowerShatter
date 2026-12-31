package io.github.ardakazanci.powershatter.settings

import com.intellij.openapi.components.service
import com.intellij.openapi.options.Configurable
import com.intellij.openapi.options.ConfigurableEP
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import io.github.ardakazanci.powershatter.engine.Intensity
import io.github.ardakazanci.powershatter.license.Subscription
import javax.swing.AbstractButton
import javax.swing.JComponent
import javax.swing.JEditorPane

class ShatterConfigurableTest : BasePlatformTestCase() {
    private lateinit var page: ShatterConfigurable
    private lateinit var component: JComponent
    private val choices get() = service<ShatterSettings>().state

    override fun setUp() {
        super.setUp()
        service<Subscription>().isLocalBuild = true
        page = ShatterConfigurable()
        component = page.createComponent()
        page.reset()
    }

    override fun tearDown() {
        try {
            page.disposeUIResources()
            service<ShatterSettings>().loadState(ShatterSettings.Choices())
        } finally {
            super.tearDown()
        }
    }

    private fun button(text: String) =
        UIUtil.findComponentsOfType(component, AbstractButton::class.java).single { it.text == text }

    fun testIsInTheSettingsDialog() {
        val extensions = Configurable.APPLICATION_CONFIGURABLE.extensionList
        val extension: ConfigurableEP<Configurable> = extensions.single { it.id == "io.github.ardakazanci.powershatter.settings" }
        assertEquals("editor", extension.parentId)
        assertInstanceOf(extension.createConfigurable(), ShatterConfigurable::class.java)
    }

    fun testSavesChoicesOnlyWhenApplied() {
        assertFalse(page.isModified)
        button("Break deleted lines").doClick()
        button("Maximum").doClick()
        button("Leave a light mark when you type").doClick()
        assertTrue(page.isModified)
        assertEquals(ShatterSettings.Choices(), choices)

        page.apply()
        assertFalse(page.isModified)
        assertFalse(choices.breaksLines)
        assertTrue(choices.marksTyping)
        assertEquals(Intensity.MAXIMUM, choices.intensity)
    }

    fun testDisablesChoicesThatHaveNoEffect() {
        button("Crack lines with errors").doClick()
        assertFalse(button("Seal the crack with gold when the error is fixed").isEnabled)
        button("Reduce motion").doClick()
        assertFalse(button("Maximum").isEnabled)
        button("Enable effects").doClick()
        assertFalse(button("Break deleted lines").isEnabled)
        assertFalse(button("Play").isEnabled)
    }

    fun testSaysWhatNeedsASubscription() {
        val subscription = service<Subscription>()
        fun offers(shown: JComponent) = UIUtil.findComponentsOfType(shown, JEditorPane::class.java).count { "subscription" in it.text }
        assertEquals(0, offers(component))
        subscription.isLocalBuild = false
        val other = ShatterConfigurable()
        try {
            assertEquals(1, offers(other.createComponent()))
        } finally {
            other.disposeUIResources()
            subscription.isLocalBuild = true
        }
    }

    fun testLoadingSavedChoicesDoesNotPlayAnything() {
        assertFalse(page.previewForTest.isPlaying)
        choices.isReducedMotion = true
        choices.intensity = Intensity.SUBTLE
        page.reset()
        assertFalse(page.previewForTest.isPlaying)
    }
}

class EffectPreviewTest : BasePlatformTestCase() {
    private lateinit var preview: EffectPreview

    override fun setUp() {
        super.setUp()
        preview = EffectPreview(testRootDisposable)
        preview.component.setSize(500, 200)
        preview.component.doLayout()
        preview.editor.scrollPane.apply { setSize(500, 200); doLayout() }
    }

    private fun waitForTheEnd() {
        PlatformTestUtil.waitWithEventsDispatching("The preview is still playing", { !preview.isPlaying }, 20)
        assertEquals(EffectPreview.SAMPLE, preview.editor.document.text)
        assertEmpty(preview.editor.markupModel.allHighlighters)
    }

    fun testPlaysChoicesThatAreNotSavedAndPutsTheTextBack() {
        val choices = ShatterSettings.Choices().apply { marksTyping = true }
        preview.play(choices, listOf(Demo.LINE, Demo.TYPING))
        assertTrue(preview.overlay.isAnimating)
        assertFalse(preview.editor.document.text.contains("glass"))
        waitForTheEnd()
    }

    fun testCracksAndRepairsAnError() {
        preview.play(ShatterSettings.Choices(), listOf(Demo.ERROR))
        PlatformTestUtil.waitWithEventsDispatching("There's no crack", { preview.cracks.open.isNotEmpty() }, 5)
        PlatformTestUtil.waitWithEventsDispatching("The crack isn't being repaired", { preview.cracks.open.isEmpty() }, 5)
        assertEquals(1, preview.editor.markupModel.allHighlighters.size)
        waitForTheEnd()
    }

    fun testSkipsEffectsThatAreTurnedOff() {
        preview.play(ShatterSettings.Choices().apply { breaksLines = false }, listOf(Demo.LINE, Demo.TYPING))
        assertFalse(preview.isPlaying)
        preview.play(ShatterSettings.Choices().apply { cracksErrors = false }, listOf(Demo.ERROR))
        assertFalse(preview.isPlaying)
        preview.play(ShatterSettings.Choices().apply { isEnabled = false }, Demo.entries)
        assertFalse(preview.isPlaying)
    }

    fun testCanStartOverAndStopAtAnyTime() {
        repeat(5) { preview.play(ShatterSettings.Choices(), listOf(Demo.WORD)) }
        assertTrue(preview.isPlaying)
        preview.stop()
        waitForTheEnd()
    }
}
