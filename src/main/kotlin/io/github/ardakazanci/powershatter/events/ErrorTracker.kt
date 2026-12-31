package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.Disposable
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.util.Disposer
import com.intellij.util.Alarm
import io.github.ardakazanci.powershatter.render.ErrorCracks

/**
 * Decides which errors in one editor get a crack, and when a crack is repaired. Every change to the
 * document restarts the wait, so errors that come and go while someone types are never shown.
 */
internal class ErrorTracker(
    private val editor: Editor,
    private val cracks: ErrorCracks,
    private val showsRepairs: () -> Boolean,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) : Disposable, DocumentListener {
    private val alarm = Alarm(Alarm.ThreadToUse.SWING_THREAD, this)

    /** The first error of each line, or null if the document has changed since the last analysis. */
    private var errors: Map<Int, Int>? = null

    /** When the error on each line that has no crack yet was first seen. */
    private val waiting = HashMap<Int, Long>()
    private var lastChange = now()

    init {
        Disposer.register(this, cracks)
        editor.document.addDocumentListener(this, this)
    }

    /** Takes the [offsets] of all errors, as found by an analysis of the current text. */
    fun analyzed(offsets: List<Int>) {
        val document = editor.document
        errors = offsets.filter { it <= document.textLength }.sorted().groupBy(document::getLineNumber).mapValues { it.value.first() }
        update()
    }

    override fun documentChanged(event: DocumentEvent) {
        lastChange = now()
        errors = null
        waiting.clear()
        alarm.cancelAllRequests()
    }

    /** Shows and repairs what's due, and comes back when the next one is. */
    internal fun update() {
        alarm.cancelAllRequests()
        val errors = errors ?: return
        val time = now()
        var next = Long.MAX_VALUE

        val cracked = HashSet<Int>()
        for (crack in cracks.open) {
            // Splitting a line can leave the error on either part.
            val line = crack.lines.firstOrNull { it in errors && it !in cracked }
            when {
                line != null -> cracked += line
                crack.isDeleted || crack.lines.any { it in cracked } || !showsRepairs() -> cracks.remove(crack)
                time - lastChange >= GONE_MILLIS -> cracks.seal(crack)
                else -> next = minOf(next, lastChange + GONE_MILLIS)
            }
        }

        waiting.keys.retainAll(errors.keys - cracked)
        for ((line, offset) in errors) {
            if (line in cracked) continue
            val due = waiting.getOrPut(line) { time } + LASTING_MILLIS
            if (time < due) {
                next = minOf(next, due)
            } else if (cracks.open.size < MAX_CRACKS) {
                cracks.show(offset)
                waiting.remove(line)
            }
        }
        if (next != Long.MAX_VALUE) alarm.addRequest(Runnable { skipEffectOnError(cracks::clear, ::update) }, next - time)
    }

    fun repaint() = cracks.repaintAll()

    override fun dispose() {
        waiting.clear()
        errors = null
    }

    internal companion object {
        /** An error has to stay this long, without any typing, to get a crack. */
        const val LASTING_MILLIS = 1500L

        /** An error that disappears while someone types, for example inside an open comment, may come right back. */
        const val GONE_MILLIS = 700L

        const val MAX_CRACKS = 200
    }
}
