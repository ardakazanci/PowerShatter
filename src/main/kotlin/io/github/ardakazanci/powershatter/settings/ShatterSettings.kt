package io.github.ardakazanci.powershatter.settings

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import io.github.ardakazanci.powershatter.engine.Intensity
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.ShatterKind

/** Saved for the whole IDE. Effects read it every time they start, so changes apply right away. */
@Service(Service.Level.APP)
@State(name = "PowerShatter", storages = [Storage("power-shatter.xml")])
class ShatterSettings : SimplePersistentStateComponent<ShatterSettings.Choices>(Choices()) {
    class Choices : BaseState() {
        var isEnabled by property(true)
        var breaksCharacters by property(true)
        var breaksWords by property(true)
        var breaksLines by property(true)
        var reassembles by property(true)
        var marksTyping by property(false)
        var intensity by enum(Intensity.NORMAL)
        var isReducedMotion by property(false)

        val look: Look get() = Look(intensity, isReducedMotion)

        fun showsDeletion(kind: ShatterKind): Boolean = isEnabled && when (kind) {
            ShatterKind.CHARACTER -> breaksCharacters
            ShatterKind.WORD, ShatterKind.SELECTION -> breaksWords
            ShatterKind.LINE -> breaksLines
        }

        fun showsUndo(): Boolean = isEnabled && reassembles
        fun showsTyping(): Boolean = isEnabled && marksTyping
    }
}
