package at.hannibal2.skyhanni.utils.renderables.decorators

import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import java.awt.Color

interface RenderableDecorator : Renderable {
    val root: Renderable
}

interface RenderableDecoratorOnlyRender : RenderableDecorator {
    override val height: Int get() = root.height
    override val width: Int get() = root.width
    override val horizontalAlign: RenderUtils.HorizontalAlignment get() = root.horizontalAlign
    override val verticalAlign: RenderUtils.VerticalAlignment get() = root.verticalAlign
}

class UnderlinedRenderable internal constructor(override val root: Renderable, private val color: Color) : RenderableDecoratorOnlyRender {
    override val height get() = root.height + 1
    override val horizontalAlign = root.horizontalAlign
    override val verticalAlign = root.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        GuiRenderUtils.drawRect(0, height, width, 11, color.rgb)
        root.render(mouseOffsetX, mouseOffsetY)
    }

    companion object {
        fun Renderable.underlined(color: Color = Color.WHITE): Renderable = UnderlinedRenderable(this, color)
    }
}

class BoundsRenderable internal constructor(override val root: Renderable, private val color: Color) : RenderableDecorator {
    override val width = root.width
    override val height = root.height
    override val horizontalAlign = root.horizontalAlign
    override val verticalAlign = root.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        GuiRenderUtils.drawRect(0, 0, width, height, color.rgb)
        root.render(mouseOffsetX, mouseOffsetY)
    }

    companion object {
        fun Renderable.renderBounds(color: Color = LorenzColor.GREEN.toColor().addAlpha(100)): Renderable = BoundsRenderable(this, color)
    }
}
