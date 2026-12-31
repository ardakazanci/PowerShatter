package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.progress.ProcessCanceledException
import io.github.ardakazanci.powershatter.engine.Vec

private val LOG: Logger = Logger.getInstance("#io.github.ardakazanci.powershatter")

/** Past this, neighboring characters are captured as one. */
internal const val MAX_GLYPHS = 240

/** Only editors that show a file and can be edited. Consoles, diffs and previews are left alone. */
internal fun canShowEffects(editor: Editor): Boolean = !editor.isViewer && editor.editorKind == EditorKind.MAIN_EDITOR

/** The caret closest to a range, or the closest point of the range if the caret is outside it. */
internal fun caretPoint(editor: Editor, start: Int, end: Int): Vec {
    fun distance(offset: Int) = maxOf(start - offset, offset - end, 0)
    val offset = editor.caretModel.allCarets.map { it.offset }.minBy(::distance).coerceIn(start, end)
    val point = editor.offsetToPoint2D(offset)
    return Vec(point.x, point.y + editor.lineHeight / 2.0)
}

/** A broken effect must never get in the way of editing. */
internal fun skipEffectOnError(reset: () -> Unit, block: () -> Unit) {
    try {
        block()
    } catch (e: ProcessCanceledException) {
        throw e
    } catch (e: Exception) {
        reset()
        LOG.warn("Effect skipped", e)
    }
}
