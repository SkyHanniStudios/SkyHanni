package at.hannibal2.skyhanni.utils.renderables.primitives

import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.StringUtils.splitLines
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import java.awt.Color

class WrappedStringRenderable private constructor(
    text: String,
    setWidth: Int,
    config: WrappedTextRenderableConfig,
) : ScaledTextRenderable(config) {

    private val internalAlign = config.internalAlign
    private val fontRenderer: Font by lazy { Minecraft.getInstance().font }
    val map by lazy {
        text.splitLines((setWidth / scale).toInt()).split("\n").associateWith { fontRenderer.width(it) }
    }

    override val textWidth by lazy {
        if (map.size == 1) map.entries.first().value
        else map.maxOf { it.value }
    }

    override val height by lazy { map.size * lineHeight }

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        DrawContextUtils.translate(1.0, 1.0)
        DrawContextUtils.scale(scale.toFloat(), scale.toFloat())
        map.entries.forEachIndexed { index, [text, size] ->
            GuiRenderUtils.drawString(
                text,
                RenderableUtils.calculateAlignmentXOffset(size, textWidth, internalAlign).toFloat(),
                index * 10f,
                color.rgb,
            )
        }
        DrawContextUtils.scale(inverseScale.toFloat(), inverseScale.toFloat())
        DrawContextUtils.translate(-1.0, -1.0)
    }

    companion object {
        fun Renderable.Companion.wrappedText(text: String, setWidth: Int): WrappedStringRenderable =
            WrappedStringRenderable(text, setWidth, WrappedTextRenderableConfig())

        fun Renderable.Companion.wrappedText(
            text: String,
            setWidth: Int,
            config: WrappedTextRenderableConfig.() -> Unit,
        ): WrappedStringRenderable = WrappedStringRenderable(text, setWidth, WrappedTextRenderableConfig().apply(config))

        @Deprecated("Use Renderable.wrappedText with a config block instead")
        fun Renderable.Companion.wrappedText(
            text: String,
            setWidth: Int,
            scale: Double = 1.0,
            color: Color = Color.WHITE,
            horizontalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
            verticalAlign: RenderUtils.VerticalAlignment = RenderUtils.VerticalAlignment.CENTER,
            internalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT,
        ): WrappedStringRenderable = Renderable.wrappedText(text, setWidth) {
            this.scale = scale
            this.color = color
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            this.internalAlign = internalAlign
        }
    }
}

class WrappedTextRenderableConfig : TextRenderableConfig() {
    var internalAlign: RenderUtils.HorizontalAlignment = RenderUtils.HorizontalAlignment.LEFT
}
