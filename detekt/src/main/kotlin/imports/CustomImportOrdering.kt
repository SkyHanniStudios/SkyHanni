package imports

import SkyHanniRule
import dev.detekt.api.Config
import imports.ImportOrdering.ImportBlock
import imports.ImportOrdering.ImportLine
import org.jetbrains.kotlin.KtPsiSourceFileLinesMapping
import org.jetbrains.kotlin.psi.KtFile

/**
 * This rule enforces correct import ordering, while taking preprocessed imports into account.
 */
class CustomImportOrdering(config: Config) : SkyHanniRule(
    config,
    "Imports should be sorted lexicographically, with Stonecutter-conditional import blocks last and separated by a blank line.",
) {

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
    ): List<Pair<ImportBlock, ImportBlock>> =
        blocks.zipWithNext().filter { (current, next) ->
            current.inPreprocessingBlock != next.inPreprocessingBlock &&
                fileLines
                    .subList(
                        current.importLines.last().lineIndex + 1,
                        next.importLines.first().lineIndex,
                    )
                    .none(String::isBlank)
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

    private fun correctBlock(file: KtFile, fileLines: List<String>, starts: IntArray, block: ImportBlock) {
        val first = block.importLines.first()
        val last = block.importLines.last()
        val rawLines = block.importLines.map { fileLines[it.lineIndex].trim() }
        if (rawLines.any { "*/" in it || it.startsWith("//") }) return
        val prefix = if (rawLines.first().startsWith("/*")) "/*" else ""
        val sorted = block.importLines.map { it.text }.distinct().sortedWith(ImportOrdering.getOrdering())
        val replacement = prefix + sorted.joinToString("\n")
        val start = starts[first.lineIndex]
        val end = starts[last.lineIndex] + fileLines[last.lineIndex].length
        if (file.text.substring(start, end) != replacement) correct(file, start, end, replacement)
    }

    private fun correctSpacingBetween(file: KtFile, starts: IntArray, current: ImportBlock, next: ImportBlock) {
        val lineIndex = if (current.inPreprocessingBlock) next.importLines.first().lineIndex else current.importLines.last().lineIndex + 1
        correct(file, starts[lineIndex], starts[lineIndex], "\n")
    }

    override fun visitKtFile(file: KtFile) {
        val fileLines = file.text.lines()
        val blocks = ImportOrdering.createImportBlocks(fileLines)
        val sourceFileLinesMapping by lazy { KtPsiSourceFileLinesMapping(file) }
        val starts by lazy { lineStartOffsets(fileLines) }

        fun reportImports(message: String, importLines: List<ImportLine>) = importLines.forEach {
            reportIssue(message, it.lineIndex, fileLines[it.lineIndex], file, sourceFileLinesMapping)
        }

        reportImports(
            "Preprocessed import blocks must be at the end of the import list.",
            findPreprocessingBlockOrderViolation(blocks),
        )

        val insideSpacing = findSpacingInsideBlockViolations(fileLines, blocks)
        reportImports("Import blocks must not contain empty lines between imports.", insideSpacing)

        findSpacingBetweenBlocksViolations(fileLines, blocks).forEach { (current, next) ->
            reportImports(
                "Preprocessed and non-preprocessed import blocks must be separated by an empty line.",
                listOf(next.importLines.first()),
            )
            if (canCorrect(file)) correctSpacingBetween(file, starts, current, next)
        }

        val ordering = findOrderingViolations(blocks)
        reportImports(
            "Imports must be ordered in lexicographic order with \"java\", \"javax\", \"kotlin\", \"kotlinx\" and aliases in the end.",
            ordering,
        )

        if ((insideSpacing.isNotEmpty() || ordering.isNotEmpty()) && canCorrect(file)) {
            blocks.forEach { correctBlock(file, fileLines, starts, it) }
        }

        super.visitKtFile(file)
    }
}
