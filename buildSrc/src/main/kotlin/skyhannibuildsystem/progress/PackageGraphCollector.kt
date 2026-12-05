package skyhannibuildsystem.progress

import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirImport
import org.jetbrains.kotlin.fir.declarations.FirResolvedImport
import org.jetbrains.kotlin.fir.expressions.FirResolvedQualifier
import org.jetbrains.kotlin.fir.references.FirResolvedNamedReference
import org.jetbrains.kotlin.fir.symbols.FirBasedSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirCallableSymbol
import org.jetbrains.kotlin.fir.symbols.impl.FirClassLikeSymbol
import org.jetbrains.kotlin.fir.types.ConeClassLikeType
import org.jetbrains.kotlin.fir.types.ConeFlexibleType
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.ConeKotlinTypeProjection
import org.jetbrains.kotlin.fir.types.FirResolvedTypeRef
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import java.io.File

/**
 * Records the symbols under [rootPackage] each source file references, and the checker phase time spent on each file.
 * Output is one tab separated line per file: path, package, nanoseconds, line count, package#symbol references.
 */
class PackageGraphCollector(private val outputFile: File, private val rootPackage: String) {

    private val records = LinkedHashMap<String, FileRecord>()
    private var current: FileRecord? = null
    private var currentStart = 0L

    @Synchronized
    fun fileStarted(file: FirFile) {
        closeCurrent(System.nanoTime())
        val record = records.getOrPut(file.sourceFile?.path ?: file.name) {
            FileRecord(file.packageDirective.packageFqName.asString(), file.sourceFileLinesMapping?.linesCount ?: 0)
        }
        file.accept(ReferenceVisitor(record.references))
        current = record
        currentStart = System.nanoTime()
    }

    @Synchronized
    fun write() {
        current = null
        if (records.isEmpty()) return
        outputFile.parentFile?.mkdirs()
        outputFile.bufferedWriter().use { writer ->
            for ((path, record) in records) {
                val own = "${record.packageName}$SEPARATOR"
                val references = record.references.filterNot { it.startsWith(own) }.sorted().joinToString(",")
                writer.appendLine("$path\t${record.packageName}\t${record.checkNanos}\t${record.lines}\t$references")
            }
        }
    }

    private fun closeCurrent(now: Long) {
        current?.let { it.checkNanos += now - currentStart }
        current = null
    }

    private class FileRecord(val packageName: String, val lines: Int) {
        val references = HashSet<String>()
        var checkNanos = 0L
    }

    private inner class ReferenceVisitor(private val references: MutableSet<String>) : FirVisitorVoid() {

        override fun visitElement(element: FirElement) = element.acceptChildren(this)

        override fun visitImport(import: FirImport) {
            (import as? FirResolvedImport)?.let(::addImport)
            super.visitImport(import)
        }

        override fun visitResolvedNamedReference(resolvedNamedReference: FirResolvedNamedReference) {
            addSymbol(resolvedNamedReference.resolvedSymbol)
            super.visitResolvedNamedReference(resolvedNamedReference)
        }

        override fun visitResolvedTypeRef(resolvedTypeRef: FirResolvedTypeRef) {
            addType(resolvedTypeRef.coneType, depth = 0)
            super.visitResolvedTypeRef(resolvedTypeRef)
        }

        override fun visitResolvedQualifier(resolvedQualifier: FirResolvedQualifier) {
            resolvedQualifier.qualifierSymbol?.classId?.let(::addClass)
            super.visitResolvedQualifier(resolvedQualifier)
        }

        private fun addImport(import: FirResolvedImport) {
            val parent = import.resolvedParentClassId
            if (parent != null) return addClass(parent)
            val packageName = import.packageFqName
            val imported = import.importedFqName?.asString().orEmpty().removePrefix(packageName.asString()).removePrefix(".")
            add(packageName, imported.substringBefore('.').ifEmpty { STAR })
        }

        private fun addSymbol(symbol: FirBasedSymbol<*>) {
            when (symbol) {
                is FirClassLikeSymbol<*> -> addClass(symbol.classId)
                is FirCallableSymbol<*> -> symbol.callableId?.let { id ->
                    id.classId?.let(::addClass) ?: add(id.packageName, id.callableName.asString())
                }
                else -> Unit
            }
        }

        private fun addType(type: ConeKotlinType, depth: Int) {
            if (depth > MAX_TYPE_DEPTH) return
            when (type) {
                is ConeFlexibleType -> addType(type.lowerBound, depth + 1)
                is ConeClassLikeType -> addClass(type.lookupTag.classId)
                else -> Unit
            }
            for (argument in type.typeArguments) {
                (argument as? ConeKotlinTypeProjection)?.type?.let { addType(it, depth + 1) }
            }
        }

        private fun addClass(classId: ClassId) = add(classId.packageFqName, classId.outermostClassId.shortClassName.asString())

        private fun add(packageName: FqName, symbol: String) {
            val name = packageName.asString()
            if (name == rootPackage || name.startsWith("$rootPackage.")) references += "$name$SEPARATOR$symbol"
        }
    }

    private companion object {
        const val MAX_TYPE_DEPTH = 8
        const val SEPARATOR = "#"
        const val STAR = "*"
    }
}
