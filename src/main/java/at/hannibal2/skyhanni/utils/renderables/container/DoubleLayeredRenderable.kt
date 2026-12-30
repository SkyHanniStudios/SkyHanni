package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXYAligned

/**
 * Renders [topLayer] over [bottomLayer], which must be the bigger one.
 */
class DoubleLayeredRenderable internal constructor(
    private val bottomLayer: Renderable,
    private val topLayer: Renderable,
    private val config: DoubleLayeredRenderableConfig,
) : Renderable {
    override val width = bottomLayer.width
    override val height = bottomLayer.height
    override val horizontalAlign = bottomLayer.horizontalAlign
    override val verticalAlign = bottomLayer.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        if (!config.forceBottomRenderFirst) topLayer.renderXYAligned(mouseOffsetX, mouseOffsetY, width, height)
        renderBottom(mouseOffsetX, mouseOffsetY)
        if (config.forceBottomRenderFirst) topLayer.renderXYAligned(mouseOffsetX, mouseOffsetY, width, height)
    }

    private fun renderBottom(mouseOffsetX: Int, mouseOffsetY: Int) {
        val topX = mouseOffsetX + RenderableUtils.calculateAlignmentXOffset(topLayer, width)
        val topY = mouseOffsetY + RenderableUtils.calculateAlignmentYOffset(topLayer, height)
        if (config.blockBottomHover && topLayer.isHovered(topX, topY)) bottomLayer.render(width + 1, height + 1)
        else bottomLayer.render(mouseOffsetX, mouseOffsetY)
    }

    companion object {
        fun Renderable.Companion.doubleLayered(
            bottomLayer: Renderable,
            topLayer: Renderable,
            config: DoubleLayeredRenderableConfig.() -> Unit,
        ): Renderable = DoubleLayeredRenderable(bottomLayer, topLayer, DoubleLayeredRenderableConfig().apply(config))
    }
}

/**
 * [blockBottomHover] stops the bottom layer from being hovered through the top one. [forceBottomRenderFirst] is needed for items on
 * top of each other, or to see the bottom layer through a transparent top layer.
 */
class DoubleLayeredRenderableConfig(
    var blockBottomHover: Boolean = true,
    var forceBottomRenderFirst: Boolean = false,
)
