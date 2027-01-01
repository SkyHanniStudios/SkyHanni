package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.utils.renderables.AlignmentConfig
import at.hannibal2.skyhanni.utils.renderables.DefaultAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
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

internal class FixedWidthRenderable(
    private val root: Renderable,
    override val width: Int,
    config: FixedSizeRenderableConfig,
) : FixedSizeRenderable(config) {
    override val height = root.height

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        root.renderXAligned(mouseOffsetX, mouseOffsetY, width)
    }
}

internal class FixedHeightRenderable(
    private val root: Renderable,
    override val height: Int,
    config: FixedSizeRenderableConfig,
) : FixedSizeRenderable(config) {
    override val width = root.width

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        root.renderYAligned(mouseOffsetX, mouseOffsetY, height)
    }
}

internal class FixedWidthRow(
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
            RenderableUtils.withOffset(mouseOffsetX, mouseOffsetY, x = xOffset) { offsetX, offsetY ->
                renderable.renderXYAligned(offsetX, offsetY, space, height)
            }
            xOffset += space
        }
    }
}

class FixedSizeRenderableConfig(alignment: AlignmentConfig = DefaultAlignment()) : AlignmentConfig by alignment
