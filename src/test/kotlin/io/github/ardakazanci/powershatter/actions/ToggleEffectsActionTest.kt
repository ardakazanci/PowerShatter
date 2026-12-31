package io.github.ardakazanci.powershatter.actions

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.components.service
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.settings.EffectsState

class ToggleEffectsActionTest : BasePlatformTestCase() {
    fun testActionTurnsEffectsOffAndOn() {
        val action = ActionManager.getInstance().getAction("io.github.ardakazanci.powershatter.ToggleEffects")
        assertInstanceOf(action, ToggleEffectsAction::class.java)
        val state = service<EffectsState>()
        assertTrue(state.enabled)

        myFixture.testAction(action)
        assertFalse(state.enabled)

        myFixture.testAction(action)
        assertTrue(state.enabled)
    }
}
