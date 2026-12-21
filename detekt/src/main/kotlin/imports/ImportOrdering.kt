package imports

import PreprocessingPattern

object ImportOrdering {
    private val importOrder = Comparator(::compareImports)

    private val packageImportOrdering = listOf("java.", "javax.", "kotlin.", "kotlinx.")

    private val stonecutterCommentPrefixes = listOf("//?", "//~", "//$")

    data class ImportLine(
        val text: String,
        val lineIndex: Int,
    )

    data class ImportBlock(
        val inPreprocessingBlock: Boolean,
        val importLines: List<ImportLine>,
    )

    fun getOrdering(): Comparator<String> = importOrder

    private fun String.toImportText(afterSingleLineCondition: Boolean): String? = when {
        startsWith("import ") -> this
        startsWith("/*import ") -> removePrefix("/*")
        afterSingleLineCondition && startsWith("//import ") -> removePrefix("//")
        else -> null
    }

    private fun String.isStonecutterComment(): Boolean = stonecutterCommentPrefixes.any(this::startsWith)

    fun createImportBlocks(lines: List<String>): List<ImportBlock> {
        val blocks = mutableListOf<ImportBlock>()
        val currentImports = mutableListOf<ImportLine>()
        var blockDepth = 0
        var inSingleLineBranch = false
        var afterSingleLineCondition = false
        var inImportSection = false

        fun flush() {
            if (currentImports.isEmpty()) return
            blocks += ImportBlock(blockDepth > 0 || inSingleLineBranch, currentImports.toList())
            currentImports.clear()
        }

        for ([index, rawLine] in lines.withIndex()) {
            val line = rawLine.trim().removePrefix("*/")
            if (line.isBlank() || line.startsWith("package ")) continue

            val importText = line.toImportText(afterSingleLineCondition)
            val opensBlock = line.endsWith("{")
            afterSingleLineCondition = false

            when {
                importText != null -> {
                    inImportSection = true
                    currentImports += ImportLine(importText, index)
                    if (inSingleLineBranch) {
                        flush()
                        inSingleLineBranch = false
                    }
                }

                PreprocessingPattern.IF.matches(line) -> {
                    inImportSection = true
                    if (opensBlock) {
                        flush()
                        blockDepth++
                    } else {
                        afterSingleLineCondition = true
                    }
                }

                PreprocessingPattern.ELSEIF.matches(line) ||
                    PreprocessingPattern.ELSE.matches(line) -> {
                    flush()
                    if (!opensBlock) {
                        blockDepth = (blockDepth - 1).coerceAtLeast(0)
                        inSingleLineBranch = true
                        afterSingleLineCondition = true
                    }
                }

                PreprocessingPattern.ENDIF.matches(line) -> {
                    flush()
                    blockDepth = (blockDepth - 1).coerceAtLeast(0)
                }

                line.isStonecutterComment() -> flush()

                inImportSection -> break
            }
        }

        flush()

        return blocks
    }

    private fun compareImports(import1: String, import2: String): Int {
        val path1 = import1.removePrefix("import ").substringBefore(" as ")
        val path2 = import2.removePrefix("import ").substringBefore(" as ")

        val alias1 = import1.contains(" as ")
        val alias2 = import2.contains(" as ")

        val index1 = packageImportOrdering.indexOfFirst(path1::startsWith)
        val index2 = packageImportOrdering.indexOfFirst(path2::startsWith)

        return when {
            alias1 && alias2 -> path1.compareTo(path2)
            alias1 -> 1
            alias2 -> -1
            index1 == -1 && index2 == -1 -> path1.compareTo(path2)
            index1 == -1 -> -1
            index2 == -1 -> 1
            index1 != index2 -> index1.compareTo(index2)
            else -> path1.compareTo(path2)
        }
    }
}
