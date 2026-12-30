package at.hannibal2.skyhanni.utils.renderables.container.table

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import com.mojang.blaze3d.platform.InputConstants

class SearchableScrollTableRenderable internal constructor(
    rows: TableRows,
    searchTexts: Collection<String?>,
    height: Int,
    textInput: TextInput,
    key: Int,
    config: ScrollTableConfig,
) : ScrollTableRenderable(rows, height, config, reserveTips = true) {
    init {
        val content = rows.withSearchTexts(searchTexts)
        showRows(Renderable.filterList(content, textInput.textBox))
        textInput.registerToEvent(key) { showRows(Renderable.filterList(content, textInput.textBox)) }
    }

    companion object {
        fun Renderable.Companion.searchableScrollTable(
            content: Map<List<Renderable>, String?>,
            height: Int,
            textInput: TextInput,
            key: Int,
            config: ScrollTableConfig.() -> Unit,
        ): Renderable {
            val tableConfig = ScrollTableConfig().apply(config)
            val rows = TableRows(content.keys, tableConfig)
            return SearchableScrollTableRenderable(rows, content.values, height, textInput, key, tableConfig).withHeader()
        }

        @Deprecated("Use Renderable.searchableScrollTable with a config block instead")
        fun Renderable.Companion.searchableScrollTable(
            content: Map<List<Renderable>, String?>,
            height: Int,
            scrollValue: ScrollValue = ScrollValue(),
            velocity: Double = 2.0,
            button: InputConstants.Key? = null,
            textInput: TextInput,
            key: Int,
            xSpacing: Int = 1,
            ySpacing: Int = 0,
            header: List<Renderable> = emptyList(),
            bypassChecks: Boolean = false,
            showScrollableTipsInList: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = searchableScrollTable(content, height, textInput, key) {
            this.scrollValue = scrollValue
            this.velocity = velocity
            this.button = button
            this.xSpacing = xSpacing
            this.ySpacing = ySpacing
            this.header = header
            this.useEmptySpace = true
            this.bypassChecks = bypassChecks
            this.showScrollableTipsInList = showScrollableTipsInList
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }
    }
}
