package io.github.ardakazanci.powershatter.settings

import com.intellij.openapi.components.Service

/** Whether effects are on. Kept in memory only, so it resets to on when the IDE restarts. */
@Service(Service.Level.APP)
class EffectsState {
    @Volatile
    var enabled: Boolean = true
}
