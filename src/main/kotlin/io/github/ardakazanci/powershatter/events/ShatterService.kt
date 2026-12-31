package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.Disposer
import com.intellij.ui.LicensingFacade
import io.github.ardakazanci.powershatter.license.Subscription
import io.github.ardakazanci.powershatter.render.ErrorCracks
import io.github.ardakazanci.powershatter.render.ShardSprites
import io.github.ardakazanci.powershatter.render.ShatterOverlay
import io.github.ardakazanci.powershatter.settings.ShatterSettings
import java.awt.Rectangle

/** Connects what happens in an editor to that editor's overlay. */
@Service(Service.Level.APP)
class ShatterService : Disposable {
    private val sprites = ShardSprites()
    private val choices get() = service<ShatterSettings>().state
    private val overlays = HashMap<Editor, ShatterOverlay>()
    private val trackers = HashMap<Editor, ErrorTracker>()
    private var isDisposed = false

    /** Any change, including the next undo, ends a return that's still running. */
    private val finishBeforeChange = object : DocumentListener {
        override fun beforeDocumentChange(event: DocumentEvent) {
            if (!ApplicationManager.getApplication().isDispatchThread) return
            skipEffectOnError({}) {
                overlays.forEach { (editor, overlay) -> if (editor.document === event.document) overlay.finishAssembly() }
            }
        }
    }

    init {
        val deletions = DeletionListener({ choices.showsDeletion(it) }, ::visibleArea) { editor, deleted ->
            overlay(editor)?.shatter(deleted, choices.look)
        }
        val undo = UndoListener({ choices.showsUndo() }, ::areaAfterScrolling) { editor, restored ->
            overlay(editor)?.assemble(restored, choices.look)
        }
        val typing = TypingListener({ choices.showsTyping() }, ::visibleArea) { editor, points ->
            overlay(editor)?.mark(points, choices.look)
        }

        val documents = EditorFactory.getInstance().eventMulticaster
        documents.addDocumentListener(finishBeforeChange, this)
        documents.addDocumentListener(deletions, this)
        documents.addDocumentListener(undo, this)
        val actions = ApplicationManager.getApplication().messageBus.connect(this)
        actions.subscribe(AnActionListener.TOPIC, deletions)
        actions.subscribe(AnActionListener.TOPIC, undo)
        actions.subscribe(AnActionListener.TOPIC, typing)
        actions.subscribe(LicensingFacade.LicenseStateListener.TOPIC, LicensingFacade.LicenseStateListener { licenseChanged() })
    }

    /** Takes the offsets of all errors in [editor], or null if they aren't being looked for. */
    internal fun analyzed(editor: Editor, errors: List<Int>?) {
        if (errors == null || !showsErrors()) {
            trackers[editor]?.let(Disposer::dispose)
        } else if (canShowEffects(editor)) {
            val tracker = trackers[editor] ?: if (errors.isEmpty()) return else createTracker(editor)
            tracker.analyzed(errors)
        }
    }

    /** Adds or removes cracks to match the settings. The other effects pick up new settings when they next start. */
    fun choicesChanged() = skipEffectOnError({}) {
        if (!showsErrors()) {
            trackers.values.toList().forEach(Disposer::dispose)
            return@skipEffectOnError
        }
        trackers.values.forEach { it.repaint() }
        for (editor in EditorFactory.getInstance().allEditors) {
            val project = editor.project ?: continue
            if (editor in trackers || !canShowEffects(editor) || !canTrustErrors(project)) continue
            analyzed(editor, findErrors(project, editor.document))
        }
    }

    private fun showsErrors() = choices.showsErrors() && service<Subscription>().isActive

    /** Licenses can change on any thread. */
    private fun licenseChanged() {
        ApplicationManager.getApplication().invokeLater(::choicesChanged) { isDisposed }
    }

    private fun createTracker(editor: Editor): ErrorTracker {
        val tracker = ErrorTracker(editor, ErrorCracks(editor) { choices.look }, { choices.showsRepairs() })
        trackers[editor] = tracker
        Disposer.register(tracker) { trackers.remove(editor) }
        EditorUtil.disposeWithEditor(editor, tracker)
        return tracker
    }

    private fun visibleArea(editor: Editor): Rectangle? =
        if (editor.contentComponent.isShowing) editor.scrollingModel.visibleArea else null

    /** Undo can scroll to the text it restores, and the pieces belong where that ends. */
    private fun areaAfterScrolling(editor: Editor): Rectangle? =
        if (editor.contentComponent.isShowing) editor.scrollingModel.visibleAreaOnScrollingFinished else null

    private fun overlay(editor: Editor): ShatterOverlay? =
        if (editor.isDisposed) null else overlays.getOrPut(editor) { createOverlay(editor) }

    private fun createOverlay(editor: Editor): ShatterOverlay {
        val overlay = ShatterOverlay(editor, sprites)
        Disposer.register(overlay) { overlays.remove(editor) }
        EditorUtil.disposeWithEditor(editor, overlay)
        return overlay
    }

    override fun dispose() {
        isDisposed = true
        overlays.values.toList().forEach(Disposer::dispose)
        trackers.values.toList().forEach(Disposer::dispose)
        sprites.clear()
    }
}

/** Starts listening once a project is open, including right after the plugin is installed. */
class ShatterStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        service<ShatterService>()
    }
}
