package io.github.ardakazanci.powershatter.settings

import com.intellij.openapi.components.service
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBRadioButton
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.Cell
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.selected
import com.intellij.ui.layout.not
import io.github.ardakazanci.powershatter.actions.ToggleEffectsAction
import io.github.ardakazanci.powershatter.engine.Intensity
import io.github.ardakazanci.powershatter.events.ShatterService
import io.github.ardakazanci.powershatter.license.Subscription
import java.awt.Component
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import javax.swing.AbstractButton
import kotlin.reflect.KMutableProperty1

/** Settings | Editor | Power Shatter. */
class ShatterConfigurable : BoundConfigurable("Power Shatter") {
    private val choices get() = service<ShatterSettings>().state
    private lateinit var preview: EffectPreview
    private lateinit var enabled: Cell<JBCheckBox>
    private lateinit var characters: Cell<JBCheckBox>
    private lateinit var words: Cell<JBCheckBox>
    private lateinit var lines: Cell<JBCheckBox>
    private lateinit var undo: Cell<JBCheckBox>
    private lateinit var errors: Cell<JBCheckBox>
    private lateinit var repairs: Cell<JBCheckBox>
    private lateinit var typing: Cell<JBCheckBox>
    private lateinit var reducedMotion: Cell<JBCheckBox>
    private val intensities = LinkedHashMap<Intensity, Cell<JBRadioButton>>()

    internal val previewForTest get() = preview

    override fun createPanel(): DialogPanel {
        preview = EffectPreview(disposable!!)
        intensities.clear()
        return panel {
            row {
                enabled = checkBox("Enable effects").bindTo(ShatterSettings.Choices::isEnabled)
                    .whenChosen { if (it) play(*Demo.entries.toTypedArray()) else preview.stop() }
                val shortcut = KeymapUtil.getFirstKeyboardShortcutText(ToggleEffectsAction.ID)
                if (shortcut.isNotEmpty()) enabled.comment("You can also press $shortcut.")
            }
            rowsRange {
                group("Effects") {
                    row {
                        characters = checkBox("Break deleted characters").bindTo(ShatterSettings.Choices::breaksCharacters)
                            .whenChosen { if (it) play(Demo.CHARACTER) }
                    }
                    row {
                        words = checkBox("Break deleted words and selections").bindTo(ShatterSettings.Choices::breaksWords)
                            .whenChosen { if (it) play(Demo.WORD) }
                    }
                    row {
                        lines = checkBox("Break deleted lines").bindTo(ShatterSettings.Choices::breaksLines)
                            .whenChosen { if (it) play(Demo.LINE) }
                    }
                    row {
                        undo = checkBox("Put deleted text back together on undo").bindTo(ShatterSettings.Choices::reassembles)
                            .whenChosen { if (it) playDeletion() }
                    }
                    row {
                        errors = checkBox("Crack lines with errors").bindTo(ShatterSettings.Choices::cracksErrors)
                            .whenChosen { if (it) play(Demo.ERROR) }
                    }
                    indent {
                        row {
                            repairs = checkBox("Seal the crack with gold when the error is fixed")
                                .bindTo(ShatterSettings.Choices::repairsErrors)
                                .whenChosen { if (it) play(Demo.ERROR) }
                        }.enabledIf(errors.selected)
                        val subscription = service<Subscription>()
                        if (!subscription.isActive) row {
                            comment("These two effects need a subscription. <a>Subscribe or start a trial</a>") {
                                // The IDE's dialog for it only shows once the settings are closed, so press OK there.
                                DialogWrapper.findInstance(it.source as? Component)?.clickDefaultButton()
                                subscription.request()
                            }
                        }
                    }
                    row {
                        typing = checkBox("Leave a light mark when you type").bindTo(ShatterSettings.Choices::marksTyping)
                            .whenChosen { if (it) play(Demo.TYPING) }
                    }
                }
                group("Motion") {
                    row {
                        reducedMotion = checkBox("Reduce motion").bindTo(ShatterSettings.Choices::isReducedMotion)
                            .whenChosen { playDeletion() }
                            .comment("Text fades in place instead of breaking, and nothing moves.")
                    }
                    buttonsGroup {
                        row("Intensity:") {
                            for (intensity in Intensity.entries) {
                                intensities[intensity] = radioButton(intensity.label, intensity)
                                    .whenChosen { if (it) playDeletion() }
                            }
                        }.enabledIf(reducedMotion.selected.not())
                    }.bind({ choices.intensity }, { choices.intensity = it })
                }
            }.enabledIf(enabled.selected)
            group("Preview") {
                row { cell(preview.component).align(AlignX.FILL) }
                row { link("Play") { play(*Demo.entries.toTypedArray()) }.enabledIf(enabled.selected) }
            }
        }.also(::playWhenShown)
    }

    override fun apply() {
        super.apply()
        service<ShatterService>().choicesChanged()
    }

    private val Intensity.label: String
        get() = when (this) {
            Intensity.SUBTLE -> "Subtle"
            Intensity.NORMAL -> "Normal"
            Intensity.MAXIMUM -> "Maximum"
        }

    private fun Cell<JBCheckBox>.bindTo(choice: KMutableProperty1<ShatterSettings.Choices, Boolean>): Cell<JBCheckBox> =
        bindSelected({ choice.get(choices) }, { choice.set(choices, it) })

    /** Calls [action] when the user changes the button, but not when saved settings are loaded into it. */
    private fun <T : AbstractButton> Cell<T>.whenChosen(action: (Boolean) -> Unit): Cell<T> =
        onChangedContext { button, context -> if (!context.binding) action(button.isSelected) }

    private fun play(vararg demos: Demo) = preview.play(shownChoices(), demos.toList())

    /** Plays the largest deletion that's turned on. */
    private fun playDeletion() {
        val demo = when {
            lines.component.isSelected -> Demo.LINE
            words.component.isSelected -> Demo.WORD
            else -> Demo.CHARACTER
        }
        play(demo)
    }

    /** What's selected on screen, whether or not it has been applied. */
    private fun shownChoices() = ShatterSettings.Choices().apply {
        isEnabled = enabled.component.isSelected
        breaksCharacters = characters.component.isSelected
        breaksWords = words.component.isSelected
        breaksLines = lines.component.isSelected
        reassembles = undo.component.isSelected
        cracksErrors = errors.component.isSelected
        repairsErrors = repairs.component.isSelected
        marksTyping = typing.component.isSelected
        isReducedMotion = reducedMotion.component.isSelected
        intensity = intensities.entries.firstOrNull { it.value.component.isSelected }?.key ?: Intensity.NORMAL
    }

    private fun playWhenShown(panel: DialogPanel) {
        panel.addHierarchyListener(object : HierarchyListener {
            override fun hierarchyChanged(e: HierarchyEvent) {
                if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() == 0L || !panel.isShowing) return
                panel.removeHierarchyListener(this)
                playDeletion()
            }
        })
    }
}
