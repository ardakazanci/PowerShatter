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
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.capture.captureText
import io.github.ardakazanci.powershatter.engine.ShardSimulation
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Rectangle

/**
 * Reports text deleted with the editor's delete actions. Other changes, such as undo, reformatting,
 * refactoring and reloads from disk, don't happen inside those actions, so they're ignored.
 *
 * With several carets, one action changes the document several times. All of its deletions are reported
 * together when it ends.
 */
class DeletionListener(
    private val isEnabled: () -> Boolean,
    private val visibleArea: (Editor) -> Rectangle?,
    private val onDeleted: (Editor, List<Deletion>) -> Unit,
) : AnActionListener, DocumentListener {
    private var currentAction: AnAction? = null
    private var currentActionId = ""
    private val captured = LinkedHashMap<Editor, MutableList<Deletion>>()

    override fun beforeActionPerformed(action: AnAction, event: AnActionEvent) {
        val id = ActionManager.getInstance().getId(action) ?: return
        if (id !in DELETE_ACTIONS) return
        captured.clear()
        currentAction = action
        currentActionId = id
    }

    override fun afterActionPerformed(action: AnAction, event: AnActionEvent, result: AnActionResult) {
        if (action !== currentAction) return
        currentAction = null
        val deleted = captured.toMap()
        captured.clear()
        for ((editor, deletions) in deleted) skipOnError { onDeleted(editor, deletions) }
    }

    override fun beforeDocumentChange(event: DocumentEvent) = skipOnError {
        if (currentAction == null || event.newLength != 0 || event.document.isInBulkUpdate) return@skipOnError
        if (!ApplicationManager.getApplication().isDispatchThread) return@skipOnError
        if (!isEnabled() || PowerSaveMode.isEnabled()) return@skipOnError
        val kind = classify(currentActionId, event.oldFragment) ?: return@skipOnError

        for (editor in EditorFactory.getInstance().getEditors(event.document)) {
            if (editor.isViewer || editor.editorKind != EditorKind.MAIN_EDITOR) continue
            val area = visibleArea(editor) ?: continue
            val start = event.offset
            val end = event.offset + event.oldLength
            val room = ShardSimulation.MAX_SHARDS - captured[editor].orEmpty().sumOf { it.glyphs.size }
            val glyphs = captureText(editor, start, end, area, minOf(room, MAX_GLYPHS))
            if (glyphs.isEmpty()) continue
            captured.getOrPut(editor) { ArrayList() } += Deletion(kind, glyphs, crackOrigin(editor, start, end), area)
        }
    }

    /** The caret that deleted the text, or the closest point of the text if the caret is outside it. */
    private fun crackOrigin(editor: Editor, start: Int, end: Int): Vec {
        val offset = editor.caretModel.allCarets.map { it.offset }.minBy { distance(it, start, end) }.coerceIn(start, end)
        val point = editor.offsetToPoint2D(offset)
        return Vec(point.x, point.y + editor.lineHeight / 2.0)
    }

    private fun distance(offset: Int, start: Int, end: Int) = maxOf(start - offset, offset - end, 0)

    /** A broken effect must never get in the way of editing. */
    private inline fun skipOnError(block: () -> Unit) {
        try {
            block()
        } catch (e: ProcessCanceledException) {
            throw e
        } catch (e: Exception) {
            captured.clear()
            LOG.warn("Effect skipped", e)
        }
    }

    private companion object {
        val LOG = logger<DeletionListener>()

        /** Past this, neighboring characters break as one. */
        const val MAX_GLYPHS = 240
    }
}

private val WORD_ACTIONS = setOf(
    IdeActions.ACTION_EDITOR_DELETE_TO_WORD_START,
    IdeActions.ACTION_EDITOR_DELETE_TO_WORD_END,
    "EditorDeleteToWordStartInDifferentHumpsMode",
    "EditorDeleteToWordEndInDifferentHumpsMode",
)

private val DELETE_ACTIONS = WORD_ACTIONS + setOf(
    IdeActions.ACTION_EDITOR_BACKSPACE,
    IdeActions.ACTION_EDITOR_DELETE,
    IdeActions.ACTION_EDITOR_DELETE_LINE,
    "EditorDeleteToLineStart",
    "EditorDeleteToLineEnd",
    "EditorHungryBackSpace",
)

/** Returns null when there's nothing to break. */
internal fun classify(actionId: String, text: CharSequence): ShatterKind? = when {
    text.isBlank() -> null
    actionId == IdeActions.ACTION_EDITOR_DELETE_LINE || '\n' in text -> ShatterKind.LINE
    actionId in WORD_ACTIONS -> ShatterKind.WORD
    // Some characters, such as emoji, take two chars.
    text.trim().let { Character.codePointCount(it, 0, it.length) } == 1 -> ShatterKind.CHARACTER
    else -> ShatterKind.SELECTION
}
