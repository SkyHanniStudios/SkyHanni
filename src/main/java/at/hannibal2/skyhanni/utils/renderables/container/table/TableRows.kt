package at.hannibal2.skyhanni.utils.renderables.container.table

import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXYAligned

internal class TableRows(content: Collection<List<Renderable>>, config: TableConfig) {
    val all: List<TableRow>
    val header: TableRow?
    val body: List<TableRow>

    init {
        val hasHeader = config.header.isNotEmpty()
        val lines = if (hasHeader) listOf(config.header) + content else content
        val columns = RenderableUtils.calculateTableX(lines, config.xSpacing)
        all = lines.mapIndexed { index, cells -> TableRow(cells, columns, config, isLast = index == lines.size - 1) }
        header = if (hasHeader) all.first() else null
        body = if (hasHeader) all.drop(1) else all
    }

    fun withSearchTexts(searchTexts: Collection<String?>): Map<Renderable, String?> = body.zip(searchTexts).toMap()
}

internal class TableRow(
    private val cells: List<Renderable>,
    private val columns: List<Int>,
    config: TableConfig,
    isLast: Boolean,
) : Renderable {
    private val emptySpaceX = if (config.useEmptySpace) 0 else config.xSpacing
    private val cellHeight = (cells.maxOfOrNull { it.height } ?: 0) + if (config.useEmptySpace) config.ySpacing else 0

    override val width = (columns.sum() - emptySpaceX).coerceAtLeast(0)
    override val height = cellHeight + if (config.useEmptySpace || isLast) 0 else config.ySpacing
    override val horizontalAlign = HorizontalAlignment.LEFT
    override val verticalAlign = VerticalAlignment.TOP

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        var columnX = 0
        for ([index, cell] in cells.withIndex()) {
            RenderableUtils.withOffset(mouseOffsetX, mouseOffsetY, columnX) { cellOffsetX, cellOffsetY ->
                cell.renderXYAligned(cellOffsetX, cellOffsetY, columns[index] - emptySpaceX, cellHeight)
            }
            columnX += columns[index]
        }
    }
}

interface TableConfig {
    var header: List<Renderable>
    var xSpacing: Int
    var ySpacing: Int
    var useEmptySpace: Boolean
}

internal class DefaultTableConfig : TableConfig {
    override var header: List<Renderable> = emptyList()
    override var xSpacing: Int = 1
    override var ySpacing: Int = 0
    override var useEmptySpace: Boolean = false
}
