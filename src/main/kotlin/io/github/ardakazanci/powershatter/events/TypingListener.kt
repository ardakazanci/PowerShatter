package io.github.ardakazanci.powershatter.events

import com.intellij.ide.PowerSaveMode
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.ex.AnActionListener
import com.intellij.openapi.editor.Editor
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.Rectangle

/** Reports where a character was just typed, once it's in the document. */
class TypingListener(
    private val isEnabled: () -> Boolean,
    private val visibleArea: (Editor) -> Rectangle?,
    private val onTyped: (Editor, List<Vec>) -> Unit,
) : AnActionListener {
    override fun afterEditorTyping(c: Char, dataContext: DataContext) = skipEffectOnError({}) {
        if (!isEnabled() || c.isWhitespace() || c.isISOControl() || PowerSaveMode.isEnabled()) return@skipEffectOnError
        // Inside an injected language, the host is the editor that's on screen.
        val editor = CommonDataKeys.HOST_EDITOR.getData(dataContext) ?: CommonDataKeys.EDITOR.getData(dataContext)
        if (editor == null || !canShowEffects(editor) || editor.document.isInBulkUpdate) return@skipEffectOnError
        val area = visibleArea(editor) ?: return@skipEffectOnError
        val points = editor.caretModel.allCarets.asSequence()
            .mapNotNull { typedAt(editor, c, it.offset) }
            .filter { area.contains(it.x, it.y) }
            .take(MAX_MARKS)
            .toList()
        if (points.isNotEmpty()) onTyped(editor, points)
    }

    private companion object {
        const val MAX_MARKS = 20
    }
}

/** The middle of the character before [offset], or null if it isn't [c]. */
internal fun typedAt(editor: Editor, c: Char, offset: Int): Vec? {
    if (offset == 0 || editor.document.immutableCharSequence[offset - 1] != c) return null
    val start = editor.offsetToPoint2D(offset - 1, true, false)
    val end = editor.offsetToPoint2D(offset, false, true)
    if (start.y != end.y) return null
    return Vec((start.x + end.x) / 2, start.y + editor.lineHeight / 2.0)
}
