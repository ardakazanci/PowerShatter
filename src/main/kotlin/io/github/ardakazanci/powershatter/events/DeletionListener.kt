package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.AnActionResult
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.capture.captureGlyph

/**
 * Reports characters deleted with Backspace or Delete. Other changes, such as undo, reformatting,
 * refactoring and reloads from disk, don't happen inside those two actions, so they're ignored.
 */
class DeletionListener(
    private val isEnabled: () -> Boolean,
    private val isVisible: (Editor, CapturedGlyph) -> Boolean,
    private val onDeleted: (Editor, CapturedGlyph) -> Unit,
) : AnActionListener, DocumentListener {
    private var currentAction: AnAction? = null
    private var captured: List<Pair<Editor, CapturedGlyph>> = emptyList()

    override fun beforeActionPerformed(action: AnAction, event: AnActionEvent) {
        if (ActionManager.getInstance().getId(action) in DELETE_ACTIONS) currentAction = action
    }

    override fun afterActionPerformed(action: AnAction, event: AnActionEvent, result: AnActionResult) {
        if (action === currentAction) currentAction = null
    }

    override fun beforeDocumentChange(event: DocumentEvent) = skipOnError {
        captured = emptyList()
        if (!ApplicationManager.getApplication().isDispatchThread || !isCharacterDeletion(event)) return@skipOnError
        if (!isEnabled() || PowerSaveMode.isEnabled()) return@skipOnError

        captured = EditorFactory.getInstance().getEditors(event.document).mapNotNull { editor ->
            if (editor.isViewer || editor.editorKind != EditorKind.MAIN_EDITOR) return@mapNotNull null
            captureGlyph(editor, event.offset, event.offset + event.oldLength)
                ?.takeIf { isVisible(editor, it) }
                ?.let { editor to it }
        }
    }

    override fun documentChanged(event: DocumentEvent) = skipOnError {
        val deleted = captured
        captured = emptyList()
        for ((editor, glyph) in deleted) onDeleted(editor, glyph)
    }

    private fun isCharacterDeletion(event: DocumentEvent): Boolean {
        if (currentAction == null || event.newLength != 0 || event.document.isInBulkUpdate) return false
        // Some characters, such as emoji, take two chars.
        return event.oldLength == 1 ||
            event.oldLength == 2 && Character.isSurrogatePair(event.oldFragment[0], event.oldFragment[1])
    }

    /** A broken effect must never get in the way of editing. */
    private inline fun skipOnError(block: () -> Unit) {
        try {
            block()
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            captured = emptyList()
            LOG.warn("Effect skipped", e)
        }
    }

    private companion object {
        val LOG = logger<DeletionListener>()
        val DELETE_ACTIONS = setOf(IdeActions.ACTION_EDITOR_BACKSPACE, IdeActions.ACTION_EDITOR_DELETE)
    }
}
