package io.github.ardakazanci.powershatter.settings

import com.intellij.util.xmlb.XmlSerializer
import io.github.ardakazanci.powershatter.engine.Intensity
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.ShatterKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShatterSettingsTest {
    @Test
    fun `everything but typing is on at first`() {
        val choices = ShatterSettings.Choices()
        assertTrue(ShatterKind.entries.all(choices::showsDeletion))
        assertTrue(choices.showsUndo())
        assertFalse(choices.showsTyping())
        assertEquals(Look(Intensity.NORMAL, isReducedMotion = false), choices.look)
    }

    @Test
    fun `choices survive being saved`() {
        val choices = ShatterSettings.Choices().apply {
            isEnabled = false
            breaksWords = false
            marksTyping = true
            intensity = Intensity.MAXIMUM
            isReducedMotion = true
        }
        val loaded = XmlSerializer.deserialize(XmlSerializer.serialize(choices), ShatterSettings.Choices::class.java)
        assertEquals(choices, loaded)
        assertEquals(Intensity.MAXIMUM, loaded.intensity)
        assertFalse(loaded.isEnabled)
    }

    @Test
    fun `each effect has its own switch, and one switch turns off all of them`() {
        val choices = ShatterSettings.Choices().apply { breaksWords = false; marksTyping = true }
        assertEquals(listOf(ShatterKind.CHARACTER, ShatterKind.LINE), ShatterKind.entries.filter(choices::showsDeletion))
        choices.isEnabled = false
        assertTrue(ShatterKind.entries.none(choices::showsDeletion))
        assertFalse(choices.showsUndo())
        assertFalse(choices.showsTyping())
    }
}
