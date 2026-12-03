package at.hannibal2.skyhanni.skyhannimodule

import com.google.devtools.ksp.getClassDeclarationByName
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration

private const val VIRTUAL_ENUM_ENTRY = "at.hannibal2.skyhanni.utils.VirtualEnumEntry"

class VirtualEnumProcessor(environment: SymbolProcessorEnvironment) : BaseProcessor(environment) {

    private val annotationName = "@${VirtualEnum::class.simpleName}"
    private val generatedTypes = mutableSetOf<String>()

    override fun processSymbols(resolver: Resolver): List<KSAnnotated> {
        val annotation = VirtualEnum::class.qualifiedName ?: return emptyList()
        resolver.getSymbolsWithAnnotation(annotation).forEach { generate(resolver, it) }
        println("Generated ${generatedTypes.size} virtual enum types")
        return emptyList()
    }

    private fun generate(resolver: Resolver, symbol: KSAnnotated) {
        if (symbol !is KSClassDeclaration || symbol.classKind != ClassKind.ENUM_CLASS) {
            return logger.error("$annotationName is only valid on enum classes", symbol)
        }
        val source = symbol.containingFile ?: return
        val qualifiedName = symbol.qualifiedName?.asString() ?: return
        val names = symbol.declarations.filterIsInstance<KSClassDeclaration>()
            .filter { it.classKind == ClassKind.ENUM_ENTRY }
            .map { it.simpleName.asString() }
            .associateWith { it.toTypeName() }
        val clashes = names.entries.groupBy({ it.value }, { it.key }).filterValues { it.size > 1 }
        clashes.forEach { (name, entries) ->
            logger.error("Entries ${entries.joinToString()} of $qualifiedName convert to the same type name $name", symbol)
        }
        if (clashes.isNotEmpty()) return

        val packageName = symbol.packageName.asString()
        val typeName = "${symbol.simpleName.asString()}Type"
        val qualifiedTypeName = "$packageName.$typeName"
        if (resolver.getClassDeclarationByName(qualifiedTypeName) != null || !generatedTypes.add(qualifiedTypeName)) {
            return logger.error("$annotationName on $qualifiedName needs the type name $qualifiedTypeName, which is already taken", symbol)
        }
        val enumName = qualifiedName.removePrefix("$packageName.").takeUnless { it.substringBefore('.') in names.values } ?: qualifiedName
        codeGenerator.createNewFile(Dependencies(false, source), packageName, typeName).bufferedWriter().use {
            it.write(render(packageName, typeName, enumName, names))
        }
    }

    private fun String.toTypeName() = split('_').joinToString("") { part -> part.lowercase().replaceFirstChar { it.uppercaseChar() } }

    private fun render(packageName: String, typeName: String, enumName: String, names: Map<String, String>) = buildString {
        appendLine("package $packageName")
        appendLine()
        appendLine("import $VIRTUAL_ENUM_ENTRY")
        appendLine()
        appendLine("sealed interface $typeName : ${VIRTUAL_ENUM_ENTRY.substringAfterLast('.')}<$enumName> {")
        names.forEach { (entry, name) ->
            appendLine("    data object $name : $typeName {")
            appendLine("        override val entry: $enumName get() = $enumName.$entry")
            appendLine("    }")
        }
        appendLine("    companion object {")
        appendLine("        fun of(entry: $enumName): $typeName = when (entry) {")
        names.forEach { (entry, name) -> appendLine("            $enumName.$entry -> $name") }
        appendLine("        }")
        appendLine("    }")
        appendLine("}")
    }
}
