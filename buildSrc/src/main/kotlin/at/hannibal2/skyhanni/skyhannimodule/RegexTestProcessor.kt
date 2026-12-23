package at.hannibal2.skyhanni.skyhannimodule

import com.google.devtools.ksp.containingFile
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import java.io.OutputStreamWriter
import java.util.regex.Pattern

class RegexTestProcessor(environment: SymbolProcessorEnvironment) : BaseProcessor(environment) {

    private data class Record(
        val loadClass: String,
        val ownerClass: String,
        val property: String,
        val entry: String,
        val matches: List<String>,
        val fails: List<String>,
        val delegated: Boolean = true,
    )

    override fun processSymbols(resolver: Resolver): List<KSAnnotated> {
        val annotationName = RegexTest::class.qualifiedName ?: return emptyList()
        val symbols = resolver.getSymbolsWithAnnotation(annotationName).toList()
        val records = symbols.mapNotNull { symbol ->
            val annotation = symbol.annotations.firstOrNull { it.qualifiedName() == annotationName } ?: return@mapNotNull null
            toRecord(symbol, annotation)
        }

        val sources = symbols.mapNotNull { it.containingFile }.toTypedArray()
        val file = codeGenerator.createNewFileByPath(Dependencies(true, *sources), RESOURCE_PATH, RESOURCE_EXTENSION)
        OutputStreamWriter(file, Charsets.UTF_8).use { it.write(records.joinToString(",", "[", "]") { record -> record.toJson() }) }
        println("Generated regex test index with ${records.size} entries")
        return emptyList()
    }

    private fun toRecord(symbol: KSAnnotated, annotation: KSAnnotation): Record? {
        val matches = annotation.strings(RegexTest::matches.name)
        val fails = annotation.strings(RegexTest::fails.name)
        if (matches.isEmpty() && fails.isEmpty()) {
            logger.error("@RegexTest needs at least one string in matches or fails", symbol)
            return null
        }
        return when {
            symbol is KSPropertyDeclaration -> propertyRecord(symbol, matches, fails)
            symbol is KSClassDeclaration && symbol.classKind == ClassKind.ENUM_ENTRY -> entryRecord(symbol, matches, fails)
            else -> {
                logger.error("@RegexTest is only valid on a property or an enum entry", symbol)
                null
            }
        }
    }

    private fun propertyRecord(symbol: KSPropertyDeclaration, matches: List<String>, fails: List<String>): Record? {
        val owner = symbol.parentDeclaration as? KSClassDeclaration
        if (owner == null) {
            logger.error("@RegexTest is only valid on a property inside a class or object", symbol)
            return null
        }
        val delegated = symbol.isDelegated()
        if (!delegated && !symbol.holdsPatterns()) {
            logger.error("@RegexTest on a property without a delegate needs a Pattern, a String, or a List of either", symbol)
            return null
        }
        return Record(owner.loadClass(), owner.binaryName(), symbol.simpleName.asString(), "", matches, fails, delegated)
    }

    private fun KSPropertyDeclaration.holdsPatterns(): Boolean {
        val type = type.resolve()
        val name = type.declaration.qualifiedName?.asString()
        if (name in patternTypes) return true
        if (name != List::class.qualifiedName) return false
        return type.arguments.firstOrNull()?.type?.resolve()?.declaration?.qualifiedName?.asString() in patternTypes
    }

    private fun entryRecord(symbol: KSClassDeclaration, matches: List<String>, fails: List<String>): Record? {
        val enumClass = symbol.parentDeclaration as? KSClassDeclaration ?: return null
        val delegated = enumClass.declarations
            .filterIsInstance<KSPropertyDeclaration>()
            .filter { it.isDelegated() }
            .map { it.simpleName.asString() }
            .toList()
        val target = delegated.singleOrNull()
        if (target == null) {
            logger.error(
                "@RegexTest on an enum entry needs ${enumClass.simpleName.asString()} to have exactly one delegated property, " +
                    "found: $delegated",
                symbol,
            )
            return null
        }
        return Record(enumClass.loadClass(), enumClass.binaryName(), target, symbol.simpleName.asString(), matches, fails)
    }

    private fun Record.toJson(): String = listOf(
        Record::loadClass.name to loadClass.toJson(),
        Record::ownerClass.name to ownerClass.toJson(),
        Record::property.name to property.toJson(),
        Record::entry.name to entry.toJson(),
        Record::matches.name to matches.toJson(),
        Record::fails.name to fails.toJson(),
        Record::delegated.name to delegated.toString(),
    ).joinToString(",", "{", "}") { (name, value) -> "${name.toJson()}:$value" }

    private fun List<String>.toJson(): String = joinToString(",", "[", "]") { it.toJson() }

    private fun String.toJson(): String = buildString {
        append('"')
        for (char in this@toJson) {
            when {
                char == '"' || char == '\\' -> append('\\').append(char)
                char.isISOControl() -> append(UNICODE_ESCAPE.format(char.code))
                else -> append(char)
            }
        }
        append('"')
    }

    private fun KSAnnotation.qualifiedName(): String? = annotationType.resolve().declaration.qualifiedName?.asString()

    private fun KSAnnotation.argument(name: String): Any? = arguments.firstOrNull { it.name?.asString() == name }?.value

    private fun KSAnnotation.strings(name: String): List<String> = (argument(name) as? List<*>).orEmpty().filterIsInstance<String>()

    private fun KSClassDeclaration.loadClass(): String =
        (parentDeclaration as? KSClassDeclaration)?.takeIf { isCompanionObject }?.binaryName() ?: binaryName()

    private fun KSClassDeclaration.binaryName(): String {
        val names = generateSequence<KSDeclaration>(this) { it.parentDeclaration }
            .map { it.simpleName.asString() }
            .toList()
            .asReversed()
            .joinToString(NESTED_SEPARATOR)
        val packageName = packageName.asString()
        return if (packageName.isEmpty()) names else "$packageName.$names"
    }

    companion object {
        private val patternTypes = setOf(Pattern::class.qualifiedName, Regex::class.qualifiedName, String::class.qualifiedName)
        private const val RESOURCE_PATH = "assets/skyhanni/regextests"
        private const val RESOURCE_EXTENSION = "json"
        private const val NESTED_SEPARATOR = "$"
        private const val UNICODE_ESCAPE = "\\u%04x"
    }
}
