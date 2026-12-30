package at.hannibal2.skyhanni.utils.renderables.container.table

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical

class SearchableTableRenderable internal constructor(
    content: Map<List<Renderable>, String?>,
    private val textInput: TextInput,
    key: Int,
    config: TableRenderableConfig,
) : Renderable {
    private val rows = TableRows(content.keys, config)
    private val searchTexts = rows.withSearchTexts(content.values)
    private var visibleRows = filterRows()

    override val width = rows.all.maxOfOrNull { it.width } ?: 0
    override val height = rows.all.sumOf { it.height }
    override val horizontalAlign = config.horizontalAlign
    override val verticalAlign = config.verticalAlign

    init {
        textInput.registerToEvent(key) { visibleRows = filterRows() }
    }

    private fun filterRows(): Renderable =
        Renderable.vertical(listOfNotNull(rows.header) + Renderable.filterList(searchTexts, textInput.textBox))

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) = visibleRows.render(mouseOffsetX, mouseOffsetY)

    companion object {
        fun Renderable.Companion.searchableTable(
            content: Map<List<Renderable>, String?>,
            textInput: TextInput,
            key: Int,
            config: TableRenderableConfig.() -> Unit,
        ): Renderable = SearchableTableRenderable(content, textInput, key, TableRenderableConfig().apply(config))

        @Deprecated("Use Renderable.searchableTable with a config block instead")
        fun Renderable.Companion.searchableTable(
            content: Map<List<Renderable>, String>,
            textInput: TextInput,
            key: Int,
            xSpacing: Int = 1,
            ySpacing: Int = 0,
            header: List<Renderable> = emptyList(),
            useEmptySpace: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = searchableTable(content, textInput, key) {
            this.xSpacing = xSpacing
            this.ySpacing = ySpacing
            this.header = header
            this.useEmptySpace = useEmptySpace
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }
    }
}
