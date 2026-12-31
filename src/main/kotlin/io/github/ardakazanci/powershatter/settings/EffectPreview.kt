package io.github.ardakazanci.powershatter.settings

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.command.CommandProcessor
import com.intellij.openapi.command.undo.UndoUtil
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.colors.CodeInsightColors
import com.intellij.openapi.editor.ex.EditorEx
import com.intellij.openapi.editor.highlighter.EditorHighlighterFactory
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.util.Disposer
import com.intellij.ui.JBColor
import com.intellij.util.Alarm
import com.intellij.util.ui.JBUI
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.capture.Restoration
import io.github.ardakazanci.powershatter.capture.captureText
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.events.MAX_GLYPHS
import io.github.ardakazanci.powershatter.events.caretPoint
import io.github.ardakazanci.powershatter.events.typedAt
import io.github.ardakazanci.powershatter.render.ErrorCracks
import io.github.ardakazanci.powershatter.render.ShardSprites
import io.github.ardakazanci.powershatter.render.ShatterOverlay
import java.awt.Dimension
import javax.swing.JComponent

/** Something the preview can show. */
internal enum class Demo { CHARACTER, WORD, LINE, ERROR, TYPING }

/**
 * A small editor that plays effects with choices that haven't been saved yet. It uses the same overlay as
 * real editors, so what it shows is what people get. The listeners ignore it, because it isn't a main editor.
 */
internal class EffectPreview(parent: Disposable) : Disposable {
    private val document = EditorFactory.getInstance().createDocument(SAMPLE).also(UndoUtil::disableUndoFor)
    internal val editor = EditorFactory.getInstance().createViewer(document, null, EditorKind.PREVIEW) as EditorEx
    private val sprites = ShardSprites()
    internal val overlay = ShatterOverlay(editor, sprites)
    private var look = Look()
    internal val cracks = ErrorCracks(editor) { look }
    private var underline: RangeHighlighter? = null
    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)
    private val waiting = ArrayDeque<Demo>()

    val component: JComponent get() = editor.component
    val isPlaying: Boolean get() = !alarm.isEmpty || overlay.isAnimating || cracks.isAnimating

    init {
        Disposer.register(parent, this)
        Disposer.register(this, overlay)
        Disposer.register(this, cracks)
        editor.settings.apply {
            isLineNumbersShown = false
            isLineMarkerAreaShown = false
            isFoldingOutlineShown = false
            isRightMarginShown = false
            isCaretRowShown = false
            isIndentGuidesShown = false
            additionalLinesCount = 1
            additionalColumnsCount = 0
        }
        val xml = FileTypeManager.getInstance().getFileTypeByExtension("xml")
        editor.highlighter = EditorHighlighterFactory.getInstance().createEditorHighlighter(xml, editor.colorsScheme, null)
        editor.setBorder(JBUI.Borders.empty(4, 8))
        component.border = JBUI.Borders.customLine(JBColor.border())
        component.preferredSize = Dimension(JBUI.scale(420), editor.lineHeight * (document.lineCount + 1))
    }

    /** Plays [demos] one after another, leaving out those that are turned off. Replaces what was playing. */
    fun play(choices: ShatterSettings.Choices, demos: List<Demo>) {
        stop()
        look = choices.look
        waiting += demos
        next(choices)
    }

    /** Puts the sample text back. Pieces that are already falling finish on their own. */
    fun stop() {
        alarm.cancelAllRequests()
        waiting.clear()
        cracks.clear()
        removeUnderline()
        edit { setText(SAMPLE) }
    }

    private fun next(choices: ShatterSettings.Choices) {
        when (waiting.removeFirstOrNull() ?: return) {
            Demo.CHARACTER -> delete(choices, ShatterKind.CHARACTER, "k")
            Demo.WORD -> delete(choices, ShatterKind.WORD, "Break")
            Demo.LINE -> delete(choices, ShatterKind.LINE, SAMPLE.lines()[1] + "\n")
            Demo.ERROR -> if (choices.showsErrors()) showError(choices) else next(choices)
            Demo.TYPING -> if (choices.showsTyping()) type(choices, 0) else next(choices)
        }
    }

    private fun delete(choices: ShatterSettings.Choices, kind: ShatterKind, text: String) {
        if (!choices.showsDeletion(kind)) return next(choices)
        val start = SAMPLE.indexOf(text)
        val end = start + text.length
        editor.caretModel.moveToOffset(end)
        val area = editor.scrollingModel.visibleArea
        val deletion = Deletion(kind, captureText(editor, start, end, area, MAX_GLYPHS), caretPoint(editor, start, end), area)
        edit { deleteString(start, end) }
        overlay.shatter(listOf(deletion), choices.look)

        later(PAUSE) {
            edit { insertString(start, text) }
            if (choices.showsUndo()) {
                val glyphs = captureText(editor, start, end, editor.scrollingModel.visibleArea, MAX_GLYPHS)
                overlay.assemble(Restoration(kind, glyphs, caretPoint(editor, start, end)), choices.look)
            }
            later(PAUSE) { next(choices) }
        }
    }

    /** Leaves out the end of a tag for a while, and marks that the way the IDE does. */
    private fun showError(choices: ShatterSettings.Choices) {
        val end = SAMPLE.indexOf("me\"/>") + 4
        edit { deleteString(end, end + 1) }
        underline = editor.markupModel.addRangeHighlighter(
            CodeInsightColors.ERRORS_ATTRIBUTES, end - 1, end, HighlighterLayer.ERROR, HighlighterTargetArea.EXACT_RANGE,
        )
        later(PAUSE / 2) {
            cracks.show(end)
            later(PAUSE) {
                removeUnderline()
                edit { insertString(end, ">") }
                if (choices.showsRepairs()) cracks.open.forEach(cracks::seal) else cracks.clear()
                later(PAUSE * 3 / 2) { next(choices) }
            }
        }
    }

    private fun removeUnderline() {
        underline?.dispose()
        underline = null
    }

    private fun type(choices: ShatterSettings.Choices, typed: Int) {
        val start = SAMPLE.indexOf("me\"") + 2
        if (typed == TYPED.length) return later(PAUSE) {
            edit { setText(SAMPLE) }
            next(choices)
        }
        val offset = start + typed
        edit { insertString(offset, TYPED[typed].toString()) }
        if (!TYPED[typed].isWhitespace()) {
            typedAt(editor, TYPED[typed], offset + 1)?.let { overlay.mark(listOf(it), choices.look) }
        }
        later(KEY_PRESS) { type(choices, typed + 1) }
    }

    private fun edit(change: Document.() -> Unit) {
        overlay.finishAssembly()
        CommandProcessor.getInstance().runUndoTransparentAction {
            ApplicationManager.getApplication().runWriteAction { document.change() }
        }
    }

    private fun later(millis: Int, step: () -> Unit) =
        alarm.addRequest(Runnable(step), millis, ModalityState.stateForComponent(component))

    override fun dispose() {
        EditorFactory.getInstance().releaseEditor(editor)
        sprites.clear()
    }

    internal companion object {
        const val SAMPLE = """<window title="Preview">
    <glass state="intact"/>
    <button text="Break me"/>
</window>
"""
        private const val TYPED = " gently"
        private const val PAUSE = 1000
        private const val KEY_PRESS = 110
    }
}
