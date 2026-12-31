package io.github.ardakazanci.powershatter.actions

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.components.service
import com.intellij.openapi.keymap.ex.KeymapManagerEx
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.settings.ShatterSettings

class ToggleEffectsActionTest : BasePlatformTestCase() {
    fun testShortcutIsNotUsedByAnythingElse() {
        for (name in listOf("\$default", "Mac OS X 10.5+")) {
            val keymap = KeymapManagerEx.getInstanceEx().getKeymap(name) ?: continue
            val shortcut = keymap.getShortcuts(ToggleEffectsAction.ID).single()
            assertEquals(name, listOf(ToggleEffectsAction.ID), keymap.getActionIdList(shortcut))
        }
    }

    fun testActionTurnsEffectsOffAndOn() {
        val action = ActionManager.getInstance().getAction("io.github.ardakazanci.powershatter.ToggleEffects")
        assertInstanceOf(action, ToggleEffectsAction::class.java)
        val state = service<ShatterSettings>().state
        assertTrue(state.isEnabled)

        myFixture.testAction(action)
        assertFalse(state.isEnabled)

        myFixture.testAction(action)
        assertTrue(state.isEnabled)
    }
}
