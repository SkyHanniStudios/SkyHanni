package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXAligned

open class VerticalContainerRenderable protected constructor(
    final override var renderables: Collection<Renderable>,
    final override val spacing: Int = 0,
    override val horizontalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
    override val verticalAlign: RenderUtils.VerticalAlignment = RenderUtils.VerticalAlignment.TOP,
) : ContainerRenderable() {

    override val width = renderables.maxOfOrNull { it.width } ?: 0

    override val height = renderables.sumOf { it.height } + spacing * (renderables.size - 1)

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        var y = 0
        for (renderable in renderables) {
            RenderableUtils.withOffset(mouseOffsetX, mouseOffsetY, y = y) { offsetX, offsetY ->
                renderable.renderXAligned(offsetX, offsetY, width)
            }
            y += renderable.height + spacing
        }
    }

    companion object {
        fun Renderable.Companion.vertical(
            renderables: Collection<Renderable>,
            spacing: Int = 0,
            horizontalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
            verticalAlign: RenderUtils.VerticalAlignment = RenderUtils.VerticalAlignment.TOP,
        ) = VerticalContainerRenderable(renderables, spacing, horizontalAlign, verticalAlign)

        fun Renderable.Companion.vertical(
            spacing: Int = 0,
            horizontalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
            verticalAlign: RenderUtils.VerticalAlignment = RenderUtils.VerticalAlignment.TOP,
            builderAction: MutableList<Renderable>.() -> Unit,
        ) = VerticalContainerRenderable(buildList { builderAction() }, spacing, horizontalAlign, verticalAlign)

        fun Renderable.Companion.vertical(
            vararg renderables: Renderable,
            spacing: Int = 0,
            horizontalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
            verticalAlign: RenderUtils.VerticalAlignment = RenderUtils.VerticalAlignment.TOP,
        ) = VerticalContainerRenderable(renderables.asList(), spacing, horizontalAlign, verticalAlign)
    }
}
