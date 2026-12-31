package io.github.ardakazanci.powershatter.events

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.codeInsight.daemon.impl.analysis.HighlightingLevelManager
import com.intellij.ide.PowerSaveMode
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.impl.DocumentMarkupModel
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiDocumentManager

/** Reports the errors in an editor each time code analysis finishes. It can finish on any thread. */
class ErrorListener(private val project: Project) : DaemonCodeAnalyzer.DaemonListener {
    override fun daemonFinished(fileEditors: Collection<FileEditor>) {
        for (editor in fileEditors.mapNotNull { (it as? TextEditor)?.editor }) {
            val stamp = editor.document.modificationStamp
            ApplicationManager.getApplication().invokeLater({
                // After a change, these results are old, and another analysis is on its way.
                if (!editor.isDisposed && editor.document.modificationStamp == stamp && canTrustErrors(project)) {
                    skipEffectOnError({}) { service<ShatterService>().analyzed(editor, findErrors(project, editor.document)) }
                }
            }, project.disposed)
        }
    }
}

/** While indexing, or with analysis turned off, errors go missing without being fixed. */
internal fun canTrustErrors(project: Project): Boolean = !DumbService.isDumb(project) && !PowerSaveMode.isEnabled()

/** Where the errors in [document] start, or null if highlighting is turned off for the file. */
internal fun findErrors(project: Project, document: Document): List<Int>? {
    val file = PsiDocumentManager.getInstance(project).getCachedPsiFile(document)
    if (file != null && !HighlightingLevelManager.getInstance(project).shouldHighlight(file)) return null
    val markup = DocumentMarkupModel.forDocument(document, project, false) ?: return emptyList()
    return markup.allHighlighters
        // The highlight of the element under the caret ranks above errors, so compare for equality.
        .filter { it.isValid && HighlightInfo.fromRangeHighlighter(it)?.severity == HighlightSeverity.ERROR }
        .map { it.startOffset }
}
