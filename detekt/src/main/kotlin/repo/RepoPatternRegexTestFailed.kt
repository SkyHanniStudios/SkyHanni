package repo

import SkyHanniRule
import dev.detekt.api.Config
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import java.io.File

class RepoPatternRegexTestFailed(config: Config, private val ctx: RepoPatternContext) :
    SkyHanniRule(config, "All repo patterns must be accompanied by one or more passing regex test.") {

    override fun visitPropertyDelegate(delegate: KtPropertyDelegate) {
        super.visitPropertyDelegate(delegate)

        val repoPatternElement = ctx.getRepoPatternElement(delegate) ?: return
        val variableName = repoPatternElement.variableName
        val rawPattern = repoPatternElement.displayPattern

        repoPatternElement.testErrors.forEach { error ->
            delegate.reportIssue("Repo pattern `$variableName`: $error")
        }

        if (repoPatternElement.hasTemplate) return
        val compileStart = System.nanoTime()
        val patterns = repoPatternElement.patterns
        val matchStart = System.nanoTime()

        repoPatternElement.regexTests.forEach { test ->
            if (patterns.none { it.matcher(test).find() }) {
                delegate.reportIssue(
                    "Repo pattern `$variableName` failed regex test: `$test` pattern: `$rawPattern`. " +
                        "[View on Regex101](${repoPatternElement.regex101Url})",
                )
            }
        }

        repoPatternElement.failingRegexTests.forEach { test ->
            if (patterns.any { it.matcher(test).find() }) {
                delegate.reportIssue(
                    "Repo pattern `$variableName` passed regex test: `$test` pattern: `$rawPattern` " +
                        "even though it was set to fail. [View on Regex101](${repoPatternElement.regex101Url})"
                )
            }
        }

        val line = "${delegate.containingKtFile.name}\t$variableName\t${matchStart - compileStart}\t${System.nanoTime() - matchStart}\n"
        synchronized(timingFile) { timingFile.appendText(line) }
    }

    private companion object {
        val timingFile = File(System.getProperty("java.io.tmpdir"), "skyhanni-regex-timing.tsv")
    }
}
