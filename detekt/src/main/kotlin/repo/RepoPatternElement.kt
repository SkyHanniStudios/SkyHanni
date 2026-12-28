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
    val rawPattern: String,
    val regexTests: List<String>,
    val failingRegexTests: List<String>,
    val testErrors: List<String>,
) {

    val pattern by lazy { rawPattern.toPattern() }

    val regex101Url: String by lazy {
        val encodedPattern = URLEncoder.encode(rawPattern.replace("\"", "\\\""), "UTF-8")
        val urlEncodedNewLine = URLEncoder.encode("\n", "UTF-8")
        val encodedTests = regexTests.joinToString(urlEncodedNewLine) { URLEncoder.encode(it, "UTF-8") }
        "https://regex101.com/?regex=$encodedPattern&testString=$encodedTests&flavor=java"
    }

    private class ParsedTests {
        val regexTests = mutableListOf<String>()
        val failingRegexTests = mutableListOf<String>()
        val errors = mutableListOf<String>()
    }

    companion object {
        // A sentinel value to indicate that a KtPropertyDelegate has been processed but does not correspond to a valid RepoPatternElement.
        // Must be internal so that it can be accessed from RepoPatternContext.
        internal val SENTINEL_VALUE = RepoPatternElement("SENTINEL", null, "", emptyList(), emptyList(), emptyList())

        private val wrappedRegexTestPattern = "WRAPPED-REGEX-TEST: \"(?<test>.*)\"".toPattern()
        private val wrappedRegexFailPattern = "WRAPPED-REGEX-FAIL: \"(?<test>.*)\"".toPattern()
        private val annotationName = RegexTest::class.simpleName
        private val failsName = RegexTest::fails.name

        internal fun KtPropertyDelegate.asRepoPatternElement(): RepoPatternElement? {
            val expression = this.expression as? KtDotQualifiedExpression ?: return null
            val callExpression = expression.selectorExpression as? KtCallExpression ?: return null
            if (callExpression.valueArguments.size != 2) return null

            val patternKey = callExpression.valueArguments[0].getArgumentExpression() ?: return null
            val patternArg = callExpression.valueArguments[1].getArgumentExpression() ?: return null

            val rawKey = patternKey.asPlainStringOrNull()
            // We only want to match on plain pattern strings, not string templates
            val rawPattern = patternArg.asPlainStringOrNull() ?: return null

            val parent = parent as? KtProperty ?: return null
            val variableName = parent.name ?: "unknownPattern"

            val tests = ParsedTests()
            tests.addFromKDoc(parent)
            tests.addFromAnnotations(parent)
            return RepoPatternElement(variableName, rawKey, rawPattern, tests.regexTests, tests.failingRegexTests, tests.errors)
        }

        private fun KtExpression.asPlainStringOrNull(): String? {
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

        private fun KtExpression.elements(): List<KtExpression> =
            (this as? KtCollectionLiteralExpression)?.innerExpressions ?: listOf(this)

        private fun KtAnnotated.regexTestEntries(): List<KtAnnotationEntry> =
            annotationEntries.filter { it.shortName?.asString() == annotationName }

        private fun ParsedTests.addFromAnnotations(property: KtProperty) {
            property.regexTestEntries().forEach { addFromAnnotation(it) }

            val enumClass = (property.containingClassOrObject as? KtClass)?.takeIf { it.isEnum() } ?: return
            if (enumClass.getProperties().singleOrNull { it.hasDelegate() } != property) return
            enumClass.declarations.filterIsInstance<KtEnumEntry>()
                .flatMap { it.regexTestEntries() }
                .forEach { addFromAnnotation(it) }
        }

        private fun ParsedTests.addFromAnnotation(annotation: KtAnnotationEntry) {
            if (annotation.valueArguments.isEmpty()) {
                errors.add("@$annotationName needs at least one test string.")
            }
            for (argument in annotation.valueArguments) {
                val isFail = argument.getArgumentName()?.asName?.asString() == failsName
                val target = if (isFail) failingRegexTests else regexTests
                for (element in argument.getArgumentExpression()?.elements().orEmpty()) {
                    val test = element.asTestStringOrNull()
                    if (test == null) {
                        errors.add("@$annotationName arguments must be string literals without templates, found `${element.text}`.")
                    } else {
                        target.add(test)
                    }
                }
            }
        }

        private fun ParsedTests.addFromKDoc(property: KtProperty) {
            val kDoc = property.docComment ?: return

            kDoc.getDefaultSection().getContent().lines().forEach { line ->
                wrappedRegexTestPattern.matcher(line).let { matcher ->
                    if (!matcher.find()) return@let
                    val test = matcher.group("test") ?: return@let
                    regexTests.add(test)
                    return@forEach
                }
                wrappedRegexFailPattern.matcher(line).let { matcher ->
                    if (!matcher.find()) return@let
                    val test = matcher.group("test") ?: return@let
                    failingRegexTests.add(test)
                    return@forEach
                }
                if (line.contains("REGEX-TEST: ")) {
                    val test = line.substringAfter("REGEX-TEST: ")
                    if (test.trim() != test) {
                        errors.add(
                            "Plain REGEX-TEST must not contain leading or trailing whitespace. " +
                                "If the whitespace is intentional, use WRAPPED-REGEX-TEST instead.",
                        )
                    } else {
                        regexTests.add(test)
                    }
                    return@forEach
                }
                if (line.contains("REGEX-FAIL: ")) {
                    val test = line.substringAfter("REGEX-FAIL: ")
                    if (test.trim() != test) {
                        errors.add(
                            "Plain REGEX-FAIL must not contain leading or trailing whitespace. " +
                                "If the whitespace is intentional, use WRAPPED-REGEX-FAIL instead.",
                        )
                    } else {
                        failingRegexTests.add(test)
                    }
                    return@forEach
                }
            }
        }
    }
}
