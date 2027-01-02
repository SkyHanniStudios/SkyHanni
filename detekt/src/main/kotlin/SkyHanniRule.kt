import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Location
import dev.detekt.api.Rule
import dev.detekt.api.SourceLocation
import dev.detekt.api.TextLocation
import org.jetbrains.kotlin.diagnostics.PsiDiagnosticUtils
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.psiUtil.elementsInRange
import org.jetbrains.kotlin.psi.psiUtil.getNonStrictParentOfType
import java.nio.file.Path
import kotlin.io.path.Path

abstract class SkyHanniRule(config: Config, description: String) : Rule(config, description) {

    protected fun PsiElement.reportIssue(message: String) {
        report(Finding(Entity.from(this), message))
    }

    // Reference: https://github.com/detekt/detekt/
    protected fun reportIssue(
        message: String,
        lineIndex: Int,
        line: String,
        file: KtFile,
    ) {
        val document = checkNotNull(file.viewProvider.document) { "No document for ${file.virtualFilePath}" }

        val offset = document.getLineStartOffset(lineIndex)
        val endOffset = offset + line.length
        val ktElement = findFirstMeaningfulKtElementInParents(file, offset, line) ?: file
        val start = PsiDiagnosticUtils.offsetToLineAndColumn(document, offset)
        val end = PsiDiagnosticUtils.offsetToLineAndColumn(document, endOffset)

        val location = Location(
            source = SourceLocation(start.line, start.column),
            endSource = SourceLocation(end.line, end.column),
            text = TextLocation(offset, endOffset),
            path = file.absolutePath(),
        )

        report(Finding(Entity.from(ktElement, location), message))
    }

    companion object {
        private val BLANK_OR_QUOTES = """[\s"]*""".toRegex()

        private fun findFirstMeaningfulKtElementInParents(
            file: KtFile,
            offset: Int,
            line: String,
        ): PsiElement? =
            findKtElementInParents(file, offset, line)
                .firstOrNull { !BLANK_OR_QUOTES.matches(it.text) }

        private fun KtFile.absolutePath(): Path = Path(virtualFilePath)

        private fun findKtElementInParents(file: KtFile, offset: Int, line: String): Sequence<PsiElement> =
            file.elementsInRange(TextRange.create(offset, offset + line.length))
                .asSequence()
                .plus(file.findElementAt(offset))
                .mapNotNull { it?.getNonStrictParentOfType() }

    }
}
