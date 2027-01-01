package at.hannibal2.skyhanni.utils.renderables.container.table

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderable
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderableConfig
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import com.mojang.blaze3d.platform.InputConstants

open class ScrollTableRenderable internal constructor(
    rows: TableRows,
    height: Int,
    config: ScrollTableConfig,
    reserveTips: Boolean,
) : ScrollListRenderable(height - (rows.header?.height ?: 0), config) {
    private val header = rows.header

    final override var items: Collection<Renderable> = rows.body
        private set
    final override val virtualHeight get() = items.sumOf { it.height }
    final override val width = calculateWidth(reserveTips)
    final override var scroll = createScroll()
        private set

    protected fun showRows(rows: Collection<Renderable>) {
        items = rows
        scroll = createScroll()
    }

    internal fun withHeader(): Renderable {
        val header = header ?: return this
        return Renderable.vertical(header, this, horizontalAlign = horizontalAlign, verticalAlign = verticalAlign)
    }

    override fun isHovered(mouseOffsetX: Int, mouseOffsetY: Int): Boolean {
        val headerHeight = header?.height ?: 0
        return isBoxHovered(mouseOffsetX, width, mouseOffsetY - headerHeight, headerHeight + height)
    }

    companion object {
        fun Renderable.Companion.scrollTable(
            content: List<List<Renderable>>,
            height: Int,
            config: ScrollTableConfig.() -> Unit,
        ): Renderable {
            val tableConfig = ScrollTableConfig().apply(config)
            val rows = TableRows(content, tableConfig)
            return ScrollTableRenderable(rows, height, tableConfig, reserveTips = tableConfig.showScrollableTipsInList).withHeader()
        }

        @Deprecated("Use Renderable.scrollTable with a config block instead")
        fun Renderable.Companion.scrollTable(
            content: List<List<Renderable>>,
            height: Int,
            scrollValue: ScrollValue = ScrollValue(),
            velocity: Double = 2.0,
            button: InputConstants.Key? = null,
            xSpacing: Int = 1,
            ySpacing: Int = 0,
            header: List<Renderable> = emptyList(),
            bypassChecks: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = scrollTable(content, height) {
            this.scrollValue = scrollValue
            this.velocity = velocity
            this.button = button
            this.xSpacing = xSpacing
            this.ySpacing = ySpacing
            this.header = header
            this.bypassChecks = bypassChecks
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }
    }
}

class ScrollTableConfig : ScrollListRenderableConfig(), TableConfig by DefaultTableConfig() {
    init {
        snapToItems = !SkyHanniMod.feature.gui.smoothTableScrolling
    }
}
