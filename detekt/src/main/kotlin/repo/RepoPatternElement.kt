package repo

import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotated
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtCollectionLiteralExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtEscapeStringTemplateEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtStringTemplateEntryWithExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject
import java.net.URLEncoder

class RepoPatternElement private constructor(
    val variableName: String,
    val rawKey: String?,
    val rawPatterns: List<String>,
    val hasTemplate: Boolean,
    val regexTests: List<String>,
    val failingRegexTests: List<String>,
    val testErrors: List<String>,
) {

    val patterns by lazy { rawPatterns.map { it.toPattern() } }

    val displayPattern: String get() = rawPatterns.joinToString(" | ")

    val needsRegexTest: Boolean get() = hasTemplate || rawPatterns.any {
        val stripped = it.replace(exactQuantifier, "")
        regexConstructs.containsMatchIn(stripped)
    }

    val regex101Url: String by lazy {
        val encodedPattern = URLEncoder.encode(rawPatterns.firstOrNull().orEmpty().replace("\"", "\\\""), "UTF-8")
        val urlEncodedNewLine = URLEncoder.encode("\n", "UTF-8")
        val encodedTests = regexTests.joinToString(urlEncodedNewLine) { URLEncoder.encode(it, "UTF-8") }
        "https://regex101.com/?regex=$encodedPattern&testString=$encodedTests&flavor=java"
    }

    private class ParsedTests(
        val matches: MutableList<String> = mutableListOf(),
        val fails: MutableList<String> = mutableListOf(),
        val errors: MutableList<String> = mutableListOf(),
    )

    companion object {
        // A sentinel value to indicate that a KtPropertyDelegate has been processed but does not correspond to a valid RepoPatternElement.
        // Must be internal so that it can be accessed from RepoPatternContext.
        internal val SENTINEL_VALUE = RepoPatternElement("SENTINEL", null, emptyList(), false, emptyList(), emptyList(), emptyList())

        private val exactQuantifier = Regex("""\{\d+}""")
        private val regexConstructs = Regex("""(?<!\\)[.*+(){}\[|?]""")
        private val patternFunctions = setOf("pattern", "list")
        private val arrayFunctions = setOf("arrayOf")
        private val annotationName = RegexTest::class.simpleName
        private val failsName = RegexTest::fails.name

        internal fun KtPropertyDelegate.asRepoPatternElement(): RepoPatternElement? {
            val expression = this.expression as? KtDotQualifiedExpression ?: return null
            val callExpression = expression.selectorExpression as? KtCallExpression ?: return null
            if (callExpression.calleeExpression?.text !in patternFunctions) return null

            val arguments = callExpression.valueArguments.map { it.getArgumentExpression() ?: return null }
            if (arguments.size < 2) return null

            val rawKey = arguments.first().asPlainStringOrNull()
            val fallbacks = arguments.drop(1).map { it.asPlainStringOrNull() }

            val parent = parent as? KtProperty ?: return null
            val variableName = parent.name ?: "unknownPattern"

            val tests = findRegexTests(parent)
            return RepoPatternElement(
                variableName,
                rawKey,
                fallbacks.filterNotNull(),
                fallbacks.any { it == null },
                tests.matches,
                tests.fails,
                tests.errors,
            )
        }

        private fun KtExpression.asPlainStringOrNull(): String? {
            if (this is KtBinaryExpression) {
                if (operationToken != KtTokens.PLUS) return null
                val start = left?.asPlainStringOrNull() ?: return null
                val rest = right?.asPlainStringOrNull() ?: return null
                return start + rest
            }
            val template = this as? KtStringTemplateExpression ?: return null
            if (template.entries.any { it is KtStringTemplateEntryWithExpression }) return null

            return template.entries.joinToString("") { entry ->
                when (entry) {
                    is KtLiteralStringTemplateEntry -> entry.text.replace("\n", "")
                    is KtEscapeStringTemplateEntry -> entry.unescapedValue
                    else -> ""
                }
            }.removeSurrounding("\"")
        }

        private fun KtExpression.asTestStringOrNull(): String? {
            if (this is KtBinaryExpression) {
                if (operationToken != KtTokens.PLUS) return null
                val start = left?.asTestStringOrNull() ?: return null
                val rest = right?.asTestStringOrNull() ?: return null
                return start + rest
            }
            val template = this as? KtStringTemplateExpression ?: return null
            if (template.entries.any { it is KtStringTemplateEntryWithExpression }) return null
            return template.entries.joinToString("") { entry ->
                (entry as? KtEscapeStringTemplateEntry)?.unescapedValue ?: entry.text
            }
        }

        private fun KtExpression.elements(): List<KtExpression> = when {
            this is KtCollectionLiteralExpression -> innerExpressions
            this is KtCallExpression && calleeExpression?.text in arrayFunctions -> valueArguments.mapNotNull { it.getArgumentExpression() }
            else -> listOf(this)
        }

        private fun KtAnnotated.regexTestEntries(): List<KtAnnotationEntry> =
            annotationEntries.filter { it.shortName?.asString() == annotationName }

        private fun KtAnnotationEntry.parse(): ParsedTests {
            val parsed = ParsedTests()
            for (argument in valueArguments) {
                val expression = argument.getArgumentExpression() ?: continue
                val name = argument.getArgumentName()?.asName?.asString()
                val target = if (name == failsName) parsed.fails else parsed.matches
                for (element in expression.elements()) {
                    val test = element.asTestStringOrNull()
                    if (test == null) {
                        parsed.errors.add("@$annotationName arguments must be string literals without templates, found `${element.text}`.")
                    } else {
                        target.add(test)
                    }
                }
            }
            if (parsed.matches.isEmpty() && parsed.fails.isEmpty() && parsed.errors.isEmpty()) {
                parsed.errors.add("@$annotationName needs at least one test string.")
            }
            return parsed
        }

        private fun findRegexTests(property: KtProperty): ParsedTests {
            val result = ParsedTests()
            fun ParsedTests.mergeInto() {
                result.matches.addAll(matches)
                result.fails.addAll(fails)
                result.errors.addAll(errors)
            }
            property.regexTestEntries().forEach { it.parse().mergeInto() }

            val enumClass = (property.containingClassOrObject as? KtClass)?.takeIf { it.isEnum() } ?: return result
            if (enumClass.getProperties().singleOrNull { it.hasDelegate() } != property) return result
            for (entry in enumClass.declarations.filterIsInstance<KtEnumEntry>()) {
                entry.regexTestEntries().forEach { it.parse().mergeInto() }
            }
            return result
        }
    }
}
