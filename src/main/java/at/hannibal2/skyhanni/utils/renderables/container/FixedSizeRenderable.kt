package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXAligned
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXYAligned
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderYAligned

abstract class FixedSizeRenderable internal constructor(private val config: FixedSizeRenderableConfig) : Renderable {
    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign

    companion object {
        fun Renderable.Companion.fixedSizeLine(
            content: Renderable,
            width: Int,
            config: FixedSizeRenderableConfig.() -> Unit,
        ): Renderable = FixedWidthRenderable(content, width, FixedSizeRenderableConfig().apply(config))

        fun Renderable.Companion.fixedSizeLine(
            content: List<Renderable>,
            width: Int,
            config: FixedSizeRenderableConfig.() -> Unit,
        ): Renderable = FixedWidthRow(content, width, FixedSizeRenderableConfig().apply(config))

        fun Renderable.Companion.fixedSizeColumn(
            content: Renderable,
            height: Int,
            config: FixedSizeRenderableConfig.() -> Unit,
        ): Renderable = FixedHeightRenderable(content, height, FixedSizeRenderableConfig().apply(config))
    }
}

private class FixedWidthRenderable(
    private val root: Renderable,
    override val width: Int,
    config: FixedSizeRenderableConfig,
) : FixedSizeRenderable(config) {
    override val height = root.height

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        root.renderXAligned(mouseOffsetX, mouseOffsetY, width)
    }
}

private class FixedHeightRenderable(
    private val root: Renderable,
    override val height: Int,
    config: FixedSizeRenderableConfig,
) : FixedSizeRenderable(config) {
    override val width = root.width

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        root.renderYAligned(mouseOffsetX, mouseOffsetY, height)
    }
}

private class FixedWidthRow(
    private val content: List<Renderable>,
    override val width: Int,
    config: FixedSizeRenderableConfig,
) : FixedSizeRenderable(config) {
    override val height = content.maxOfOrNull { it.height } ?: 0

    private val spacing = (width - content.sumOf { it.width }) / content.size

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        var xOffset = 0
        for (renderable in content) {
            val space = renderable.width + spacing
            renderable.renderXYAligned(mouseOffsetX + xOffset, mouseOffsetY, space, height)
            xOffset += space
            DrawContextUtils.translate(space.toFloat(), 0f)
        }
        DrawContextUtils.translate(-xOffset.toFloat(), 0f)
    }
}

class FixedSizeRenderableConfig {
    var horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT
    var verticalAlign: VerticalAlignment = VerticalAlignment.TOP
}
