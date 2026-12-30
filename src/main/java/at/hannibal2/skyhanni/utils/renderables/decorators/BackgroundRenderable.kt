package at.hannibal2.skyhanni.utils.renderables.decorators

import at.hannibal2.skyhanni.utils.ColorUtils.toInt
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.render.ShaderRenderUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import io.github.notenoughupdates.moulconfig.ChromaColour
import net.minecraft.resources.Identifier
import java.awt.Color

class BackgroundRenderable internal constructor(
    override val root: Renderable,
    private val config: BackgroundRenderableConfig,
) : RenderableDecorator {
    override val width = config.fixedWidth ?: (root.width + config.padding * 2)
    override val height = config.fixedHeight ?: (root.height + config.padding * 2)
    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        val padding = config.padding
        config.layersBelow.forEach { it(width, height) }
        DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
        root.render(mouseOffsetX + padding, mouseOffsetY + padding)
        DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
        config.layersAbove.forEach { it(width, height) }
    }

    companion object {
        fun Renderable.Companion.background(content: Renderable, config: BackgroundRenderableConfig.() -> Unit) =
            BackgroundRenderable(content, BackgroundRenderableConfig().apply(config))
    }
}

class BackgroundRenderableConfig {
    var padding: Int = 2
    var radius: Int = 10
    var smoothness: Int = 2
    var fixedWidth: Int? = null
    var fixedHeight: Int? = null
    var horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT
    var verticalAlign: VerticalAlignment = VerticalAlignment.TOP

    internal val layersBelow = mutableListOf<(width: Int, height: Int) -> Unit>()
    internal val layersAbove = mutableListOf<(width: Int, height: Int) -> Unit>()

    fun fill(color: Color) = addFill { color.rgb }

    fun fill(color: ChromaColour) = addFill { color.toInt() }

    fun outline(topColor: Int, bottomColor: Int = topColor, thickness: Int, blur: Float = 0.7f, aboveContent: Boolean = false) =
        addOutline({ topColor }, { bottomColor }, thickness, blur, if (aboveContent) layersAbove else layersBelow)

    fun outline(topColor: ChromaColour, bottomColor: ChromaColour = topColor, thickness: Int = 1, blur: Float = 0.7f) =
        addOutline({ topColor.toInt() }, { bottomColor.toInt() }, thickness, blur, layersBelow)

    fun darkRect() {
        layersBelow.add { width, height -> GuiRenderUtils.drawFloatingRectDark(0, 0, width, height) }
    }

    fun image(texture: Identifier, alpha: Int = 255, radius: Int = 0, smoothness: Float = 0f) {
        layersBelow.add { width, height ->
            ShaderRenderUtils.drawRoundTexturedRect(0, 0, width, height, radius, smoothness, texture, alpha / 255f)
        }
    }

    fun image(texture: Identifier, uMin: Float, uMax: Float, vMin: Float, vMax: Float, alpha: Int = 255) {
        layersBelow.add { width, height ->
            GuiRenderUtils.drawTexturedRect(0, 0, width, height, uMin, uMax, vMin, vMax, texture, alpha / 255f)
        }
    }

    private fun addFill(color: () -> Int) {
        layersBelow.add { width, height ->
            ShaderRenderUtils.drawRoundRectDeferred(0, 0, width, height, color(), radius, smoothness.toFloat())
        }
    }

    private fun addOutline(
        topColor: () -> Int,
        bottomColor: () -> Int,
        thickness: Int,
        blur: Float,
        layers: MutableList<(width: Int, height: Int) -> Unit>,
    ) {
        layers.add { width, height ->
            ShaderRenderUtils.drawRoundRectOutlineDeferred(
                0, 0, width, height,
                topColor(),
                bottomColor(),
                thickness,
                radius,
                blur,
            )
        }
    }
}
