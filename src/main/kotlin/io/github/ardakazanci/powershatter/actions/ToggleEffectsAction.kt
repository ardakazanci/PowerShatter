package io.github.ardakazanci.powershatter.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAwareToggleAction
import io.github.ardakazanci.powershatter.events.ShatterService
import io.github.ardakazanci.powershatter.settings.ShatterSettings

class ToggleEffectsAction : DumbAwareToggleAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun isSelected(e: AnActionEvent): Boolean = service<ShatterSettings>().state.isEnabled

    override fun setSelected(e: AnActionEvent, state: Boolean) {
        service<ShatterSettings>().state.isEnabled = state
        service<ShatterService>().choicesChanged()
    }

    companion object {
        const val ID = "io.github.ardakazanci.powershatter.ToggleEffects"
    }
}
