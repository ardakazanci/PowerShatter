package io.github.ardakazanci.powershatter.events

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.fileEditor.impl.text.TextEditorProvider
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.LicensingFacade
import io.github.ardakazanci.powershatter.license.Subscription
import io.github.ardakazanci.powershatter.settings.ShatterSettings

/** Uses the IDE's own analysis of an XML file. */
class ErrorListenerTest : BasePlatformTestCase() {
    private lateinit var editor: Editor
    private val choices get() = service<ShatterSettings>().state

    override fun setUp() {
        super.setUp()
        // Also when a release is built, so that these tests always see the effects.
        service<Subscription>().isLocalBuild = true
        myFixture.configureByText("a.xml", "<a>\n  <b></c>\n</a>\n")
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
    }

    override fun tearDown() {
        try {
            EditorFactory.getInstance().releaseEditor(editor)
            service<ShatterSettings>().loadState(ShatterSettings.Choices())
            service<Subscription>().isLocalBuild = true
        } finally {
            super.tearDown()
        }
    }

    private val cracks get() = editor.markupModel.allHighlighters.size

    private fun analyze() {
        myFixture.doHighlighting()
        val fileEditor: TextEditor = TextEditorProvider.getInstance().getTextEditor(editor)
        project.messageBus.syncPublisher(DaemonCodeAnalyzer.DAEMON_EVENT_TOPIC).daemonFinished(listOf<FileEditor>(fileEditor))
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    private fun waitFor(count: Int) =
        PlatformTestUtil.waitWithEventsDispatching("Expected $count cracks, but there are $cracks", { cracks == count }, 5)

    fun testFindsOnlyErrors() {
        myFixture.doHighlighting()
        val errors = findErrors(project, editor.document)!!
        assertNotEmpty(errors)
        assertEquals(setOf(1), errors.map(editor.document::getLineNumber).toSet())
    }

    fun testCracksAndRepairsRealErrors() {
        analyze()
        assertEquals(0, cracks)
        waitFor(1)
        WriteCommandAction.runWriteCommandAction(project) { editor.document.replaceString(11, 12, "b") }
        assertEquals("<a>\n  <b></b>\n</a>\n", editor.document.text)
        analyze()
        assertEquals(1, cracks)
        waitFor(0)
    }

    fun testFollowsTheSettings() {
        analyze()
        waitFor(1)
        choices.isEnabled = false
        service<ShatterService>().choicesChanged()
        assertEquals(0, cracks)
        choices.isEnabled = true
        service<ShatterService>().choicesChanged()
        waitFor(1)
        choices.cracksErrors = false
        analyze()
        assertEquals(0, cracks)
    }

    fun testNeedsASubscription() {
        val subscription = service<Subscription>()
        assertTrue(subscription.isActive)
        subscription.isLocalBuild = false
        assertFalse(subscription.isActive)
        analyze()
        assertFalse(editor.markupModel.allHighlighters.any { it.isValid })
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()

        subscription.isLocalBuild = true
        licenseChanged()
        waitFor(1)
        subscription.isLocalBuild = false
        licenseChanged()
        assertEquals(0, cracks)
    }

    private fun licenseChanged() {
        ApplicationManager.getApplication().messageBus.syncPublisher(LicensingFacade.LicenseStateListener.TOPIC).licenseStateChanged(null)
        PlatformTestUtil.dispatchAllInvocationEventsInIdeEventQueue()
    }

    fun testClosingTheEditorEndsEverything() {
        analyze()
        waitFor(1)
        val markup = editor.markupModel
        EditorFactory.getInstance().releaseEditor(editor)
        assertEmpty(markup.allHighlighters)
        editor = EditorFactory.getInstance().createEditor(myFixture.editor.document, project, EditorKind.MAIN_EDITOR)
    }
}
