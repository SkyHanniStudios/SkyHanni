package imports

import PreprocessingPattern
import SkyHanniRule
import dev.detekt.api.Config
import org.jetbrains.kotlin.KtPsiSourceFileLinesMapping
import org.jetbrains.kotlin.psi.KtFile

/**
 * This rule enforces correct import ordering, while taking preprocessed imports into account.
 */
class CustomImportOrdering(config: Config) :
    SkyHanniRule(config, "Enforces correct import ordering, taking into account preprocessed imports.") {

    private data class ImportLine(
        val text: String,
        val lineIndex: Int,
    )

    private data class ImportBlock(
        val inPreprocessingBlock: Boolean,
        val importLines: List<ImportLine>,
    )

    private fun String.toImportText(afterSingleLineCondition: Boolean): String? = when {
        startsWith("import ") -> this
        startsWith("/*import ") -> removePrefix("/*")
        afterSingleLineCondition && startsWith("//import ") -> removePrefix("//")
        else -> null
    }

    private fun String.isStonecutterComment(): Boolean =
        STONECUTTER_COMMENT_PREFIXES.any(this::startsWith)

    private fun createImportBlocks(fileLines: List<String>): List<ImportBlock> {
        val blocks = mutableListOf<ImportBlock>()
        var currentImports = mutableListOf<ImportLine>()
        var blockDepth = 0
        var inSingleLineBranch = false
        var afterSingleLineCondition = false
        var inImportSection = false

        fun flush() {
            if (currentImports.isEmpty()) return
            blocks += ImportBlock(blockDepth > 0 || inSingleLineBranch, currentImports)
            currentImports = mutableListOf()
        }

        for ((index, rawLine) in fileLines.withIndex()) {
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

    // Preprocessed blocks must be at the end of the import list.
    private fun findPreprocessingBlockOrderViolation(
        blocks: List<ImportBlock>,
    ): List<ImportLine> {
        val firstPreprocessed = blocks.indexOfFirst { it.inPreprocessingBlock }
        if (firstPreprocessed == -1) return emptyList()

        return blocks.drop(firstPreprocessed)
            .firstOrNull { !it.inPreprocessingBlock }
            ?.let { listOf(it.importLines.first()) }
            .orEmpty()
    }

    // Must have empty lines between preprocessed and non-preprocessed blocks.
    private fun findSpacingBetweenBlocksViolations(
        fileLines: List<String>,
        blocks: List<ImportBlock>,
    ): List<ImportLine> =
        blocks.zipWithNext().mapNotNull { (current, next) ->
            val linesBetween = fileLines.subList(
                current.importLines.last().lineIndex + 1,
                next.importLines.first().lineIndex,
            )
            next.importLines.first().takeIf {
                current.inPreprocessingBlock != next.inPreprocessingBlock && linesBetween.none(String::isBlank)
            }
        }

    // Must not have empty lines inside a block.
    private fun findSpacingInsideBlockViolations(
        fileLines: List<String>,
        blocks: List<ImportBlock>,
    ): List<ImportLine> =
        blocks.flatMap { block ->
            block.importLines.zipWithNext().mapNotNull { (current, next) ->
                next.takeIf { fileLines.subList(current.lineIndex + 1, next.lineIndex).any(String::isBlank) }
            }
        }

    // Each block must be ordered according to the ordering defined in ImportOrdering.
    // Returns the first out of order import in order to not spam a lot of issues for the same block.
    private fun findOrderingViolations(
        blocks: List<ImportBlock>,
    ): List<ImportLine> =
        blocks.mapNotNull { block ->
            val sortedImports = block.importLines.map { it.text }.sortedWith(ImportOrdering.getOrdering())

            block.importLines.zip(sortedImports)
                .firstOrNull { (actual, expected) -> actual.text != expected }
                ?.first
        }

    override fun visitKtFile(file: KtFile) {
        val fileLines = file.text.lines()
        val blocks = createImportBlocks(fileLines)
        val sourceFileLinesMapping by lazy { KtPsiSourceFileLinesMapping(file) }

        fun reportImports(message: String, importLines: List<ImportLine>) = importLines.forEach {
            reportIssue(message, it.lineIndex, fileLines[it.lineIndex], file, sourceFileLinesMapping)
        }

        reportImports(
            "Preprocessed import blocks must be at the end of the import list.",
            findPreprocessingBlockOrderViolation(blocks),
        )
        reportImports(
            "Import blocks must not contain empty lines between imports.",
            findSpacingInsideBlockViolations(fileLines, blocks),
        )
        reportImports(
            "Preprocessed and non-preprocessed import blocks must be separated by an empty line.",
            findSpacingBetweenBlocksViolations(fileLines, blocks),
        )
        reportImports(
            "Imports must be ordered in lexicographic order with \"java\", \"javax\", \"kotlin\", \"kotlinx\" and aliases in the end.",
            findOrderingViolations(blocks),
        )

        super.visitKtFile(file)
    }

    companion object {
        private val STONECUTTER_COMMENT_PREFIXES = listOf("//?", "//~", "//$")
    }
}
