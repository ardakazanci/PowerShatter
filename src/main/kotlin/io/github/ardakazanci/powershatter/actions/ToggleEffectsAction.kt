package io.github.ardakazanci.powershatter.actions

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.components.service
import com.intellij.openapi.project.DumbAwareToggleAction
import io.github.ardakazanci.powershatter.settings.EffectsState

class ToggleEffectsAction : DumbAwareToggleAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun isSelected(e: AnActionEvent): Boolean = service<EffectsState>().enabled

    override fun setSelected(e: AnActionEvent, state: Boolean) {
        service<EffectsState>().enabled = state
    }
}
