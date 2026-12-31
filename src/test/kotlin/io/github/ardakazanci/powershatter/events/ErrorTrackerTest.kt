package io.github.ardakazanci.powershatter.events

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.render.ErrorCracks

class ErrorTrackerTest : BasePlatformTestCase() {
    private lateinit var editor: Editor
    private lateinit var cracks: ErrorCracks
    private lateinit var tracker: ErrorTracker
    private var time = 0L
    private var repairs = true

    /** The part of the text that's wrong. Null means there's no error. */
    private var wrong: String? = "bad"

    override fun setUp() {
        super.setUp()
        myFixture.configureByText("a.txt", "one\n  two bad\nthree\n")
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
        cracks = ErrorCracks(editor) { Look() }
        tracker = ErrorTracker(editor, cracks, { repairs }) { time }
    }

    override fun tearDown() {
        try {
            Disposer.dispose(tracker)
            EditorFactory.getInstance().releaseEditor(editor)
        } finally {
            super.tearDown()
        }
    }

    private fun analyze() {
        val text = editor.document.text
        tracker.analyzed(wrong?.let { w -> Regex(Regex.escape(w)).findAll(text).map { it.range.first }.toList() } ?: emptyList())
    }

    private fun pass(millis: Long) {
        time += millis
        tracker.update()
    }

    private fun edit(change: Document.() -> Unit) = WriteCommandAction.runWriteCommandAction(project) { editor.document.change() }

    private val highlighters get() = editor.markupModel.allHighlighters.size

    private fun crack() {
        analyze()
        pass(1500)
        assertSize(1, cracks.open)
    }

    fun testCracksAnErrorThatLasts() {
        analyze()
        assertEmpty(cracks.open)
        pass(1499)
        assertEmpty(cracks.open)
        pass(1)
        assertEquals(1..1, cracks.open.single().lines)
        analyze()
        assertSize(1, cracks.open)
    }

    fun testNeverCracksWhileTyping() {
        repeat(40) {
            analyze()
            pass(400)
            edit { insertString(0, "x") }
            pass(200)
        }
        assertEmpty(cracks.open)
        assertEquals(0, highlighters)
    }

    fun testCracksEachLineOnce() {
        edit { setText("bad bad\nbad\n\n") }
        analyze()
        pass(1500)
        assertEquals(listOf(0..0, 1..1), cracks.open.map { it.lines })
    }

    fun testStaysWhileOtherTextIsEdited() {
        crack()
        edit { insertString(0, "new line\n") }
        assertEquals(2..2, cracks.open.single().lines)
        analyze()
        pass(5000)
        assertEquals(2..2, cracks.open.single().lines)
        assertEquals(1, highlighters)
    }

    fun testStaysWhenItsLineIsSplit() {
        crack()
        edit { insertString(editor.document.text.indexOf("bad"), "\n") }
        analyze()
        pass(5000)
        assertSize(1, cracks.open)
        assertEquals(1, highlighters)
    }

    fun testSealsAFixedError() {
        crack()
        edit { replaceString(8, 11, "good") }
        assertSize(1, cracks.open)
        pass(300)
        analyze()
        assertSize(1, cracks.open)
        pass(400)
        assertEmpty(cracks.open)
        assertTrue(cracks.isAnimating)
        assertEquals(1, highlighters)
        repeat(40) { cracks.advance(0.05) }
        assertEquals(0, highlighters)
        assertFalse(cracks.isAnimating)
    }

    fun testDoesNotSealAnErrorThatComesBackWhileTyping() {
        crack()
        val error = wrong
        repeat(10) {
            wrong = if (it % 2 == 0) null else error
            edit { insertString(0, "x") }
            pass(400)
            analyze()
        }
        assertSize(1, cracks.open)
    }

    fun testSealsAtOnceWhenTheFixIsInAnotherFile() {
        crack()
        time += 10_000
        wrong = null
        analyze()
        assertEmpty(cracks.open)
        assertEquals(1, highlighters)
    }

    fun testDoesNotRepairDeletedText() {
        for (range in listOf(4..14, 4..13, 6..13, 0..18)) {
            edit { setText("one\n  two bad\nthree\n") }
            cracks.clear()
            crack()
            edit { deleteString(range.first, minOf(range.last, textLength)) }
            time += 1000
            analyze()
            assertEmpty(cracks.open)
            assertEquals("After deleting $range", 0, highlighters)
        }
    }

    fun testOnlyRepairsWhenTurnedOn() {
        repairs = false
        crack()
        wrong = null
        analyze()
        assertEquals(0, highlighters)
    }

    fun testLeavesNothingBehind() {
        crack()
        Disposer.dispose(tracker)
        assertEquals(0, highlighters)
        assertFalse(cracks.isAnimating)
        edit { insertString(0, "x") }
        tracker = ErrorTracker(editor, ErrorCracks(editor) { Look() }, { repairs }) { time }
    }

    fun testTheTimerStopsWhenACrackHasGrown() {
        crack()
        assertTrue(cracks.isAnimating)
        repeat(10) { cracks.advance(0.05) }
        assertFalse(cracks.isAnimating)
        assertSize(1, cracks.open)
    }
}
