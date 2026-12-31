package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.AnActionResult
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.project.Project
import io.github.ardakazanci.powershatter.capture.InsertedText
import io.github.ardakazanci.powershatter.capture.Restoration
import io.github.ardakazanci.powershatter.capture.captureText
import java.awt.Rectangle

/**
 * Reports text that undo puts back. Undo can apply many changes, and long ones run in bulk mode, where
 * the editor has no layout. So this only follows offsets during undo, and reads the text when it's done.
 */
class UndoListener(
    private val isEnabled: () -> Boolean,
    private val visibleArea: (Editor) -> Rectangle?,
    private val onRestored: (Editor, Restoration) -> Unit,
) : AnActionListener, DocumentListener {
    private class Changes {
        val inserted = InsertedText()

        /** Replaced or moved text means that undo reverts something other than a deletion, such as a rename. */
        var isRewrite = false
    }

    private var currentAction: AnAction? = null
    private var project: Project? = null
    private val changes = LinkedHashMap<Document, Changes>()

    override fun beforeActionPerformed(action: AnAction, event: AnActionEvent) {
        if (ActionManager.getInstance().getId(action) != IdeActions.ACTION_UNDO) return
        changes.clear()
        currentAction = action
        project = event.project
    }

    override fun afterActionPerformed(action: AnAction, event: AnActionEvent, result: AnActionResult) {
        if (action !== currentAction) return
        val restored = changes.toMap()
        currentAction = null
        project = null
        changes.clear()
        for ((document, change) in restored) skipOnError { report(document, change) }
    }

    override fun documentChanged(event: DocumentEvent) = skipOnError {
        if (currentAction == null || !ApplicationManager.getApplication().isDispatchThread) return@skipOnError
        if (!isUndoInProgress() || !isEnabled() || PowerSaveMode.isEnabled()) return@skipOnError
        val change = changes.getOrPut(event.document) { Changes() }
        if (event.oldLength > 0 && event.newLength > 0 || event.moveOffset != event.offset) change.isRewrite = true
        change.inserted.changed(event.offset, event.oldLength, event.newLength)
    }

    private fun isUndoInProgress(): Boolean =
        project?.let { UndoManager.getInstance(it).isUndoInProgress } == true ||
            UndoManager.getGlobalInstance().isUndoInProgress

    private fun report(document: Document, change: Changes) {
        if (change.isRewrite || document.isInBulkUpdate) return
        val text = document.immutableCharSequence
        val ranges = change.inserted.ranges
        val kind = ranges.mapNotNull { classify(IdeActions.ACTION_UNDO, text.subSequence(it.first, it.last + 1)) }
            .maxOrNull() ?: return

        for (editor in EditorFactory.getInstance().getEditors(document)) {
            if (!canShowEffects(editor)) continue
            val area = visibleArea(editor) ?: continue
            var room = MAX_GLYPHS
            val glyphs = ranges.flatMap { range ->
                captureText(editor, range.first, range.last + 1, area, room).also { room -= it.size }
            }
            if (glyphs.isEmpty()) continue
            onRestored(editor, Restoration(kind, glyphs, caretPoint(editor, ranges.first().first, ranges.last().last + 1)))
        }
    }

    private fun skipOnError(block: () -> Unit) = skipEffectOnError({ changes.clear() }, block)
}
