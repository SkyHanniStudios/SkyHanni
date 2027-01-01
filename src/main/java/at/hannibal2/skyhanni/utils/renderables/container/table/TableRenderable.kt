package at.hannibal2.skyhanni.utils.renderables.container.table

import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.AlignmentConfig
import at.hannibal2.skyhanni.utils.renderables.DefaultAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable

class TableRenderable internal constructor(
    content: List<List<Renderable>>,
    config: TableRenderableConfig,
) : VerticalContainerRenderable(
    TableRows(content, config).all,
    horizontalAlign = config.horizontalAlign,
    verticalAlign = config.verticalAlign,
) {
    companion object {
        fun Renderable.Companion.table(
            content: List<List<Renderable>>,
            config: TableRenderableConfig.() -> Unit,
        ): Renderable = TableRenderable(content, TableRenderableConfig().apply(config))

        /**
         * @property content Collection of rows of Renderables
         * @property xSpacing Space between rows
         * @property ySpacing Space between columns
         */
        @Deprecated("Use Renderable.table with a config block instead")
        fun Renderable.Companion.table(
            content: List<List<Renderable>>,
            xSpacing: Int = 1,
            ySpacing: Int = 0,
            useEmptySpace: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = table(content) {
            this.xSpacing = xSpacing
            this.ySpacing = ySpacing
            this.useEmptySpace = useEmptySpace
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }
    }
}

class TableRenderableConfig : TableConfig by DefaultTableConfig(), AlignmentConfig by DefaultAlignment()
