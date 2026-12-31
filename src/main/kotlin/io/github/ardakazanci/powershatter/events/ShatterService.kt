package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.ex.util.EditorUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.Disposer
import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.render.ShardSprites
import io.github.ardakazanci.powershatter.render.ShatterOverlay
import io.github.ardakazanci.powershatter.settings.EffectsState
import java.awt.geom.Rectangle2D

/** Connects deletions to the overlay of the editor they happened in. */
@Service(Service.Level.APP)
class ShatterService : Disposable {
    private val sprites = ShardSprites()
    private val overlays = HashMap<Editor, ShatterOverlay>()

    init {
        val listener = DeletionListener({ service<EffectsState>().enabled }, ::isVisible, ::shatter)
        EditorFactory.getInstance().eventMulticaster.addDocumentListener(listener, this)
        ApplicationManager.getApplication().messageBus.connect(this)
            .subscribe(AnActionListener.TOPIC, listener)
    }

    private fun isVisible(editor: Editor, glyph: CapturedGlyph): Boolean {
        val area = Rectangle2D.Double(glyph.x, glyph.y, glyph.width, glyph.lineHeight.toDouble())
        return editor.contentComponent.isShowing && area.intersects(editor.scrollingModel.visibleArea)
    }

    private fun shatter(editor: Editor, glyph: CapturedGlyph) {
        if (editor.isDisposed) return
        overlays.getOrPut(editor) { createOverlay(editor) }.shatter(glyph)
    }

    private fun createOverlay(editor: Editor): ShatterOverlay {
        val overlay = ShatterOverlay(editor, sprites)
        Disposer.register(overlay) { overlays.remove(editor) }
        EditorUtil.disposeWithEditor(editor, overlay)
        return overlay
    }

    override fun dispose() {
        overlays.values.toList().forEach(Disposer::dispose)
        sprites.clear()
    }
}

/** Starts listening once a project is open, including right after the plugin is installed. */
class ShatterStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        service<ShatterService>()
    }
}
