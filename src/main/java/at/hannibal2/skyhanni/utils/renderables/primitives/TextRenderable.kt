package at.hannibal2.skyhanni.utils.renderables.primitives

import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.renderables.AlignmentConfig
import at.hannibal2.skyhanni.utils.renderables.DefaultAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.awt.Color

// Extension Functions are not inside their Companion Objects, as it would be ambiguous on import.
// Therefore, they are in the top level and the constructors are just internal not private as they should be.

fun Renderable.Companion.text(text: String): StringRenderable = StringRenderable(text, TextRenderableConfig())

fun Renderable.Companion.text(text: String, config: TextRenderableConfig.() -> Unit): StringRenderable =
    StringRenderable(text, TextRenderableConfig().apply(config))

fun Renderable.Companion.text(builder: StringBuilder.() -> Unit): StringRenderable = Renderable.text(buildString(builder))

fun Renderable.Companion.text(text: Component): TextRenderable = TextRenderable(text, TextRenderableConfig())

fun Renderable.Companion.text(text: Component, config: TextRenderableConfig.() -> Unit): TextRenderable =
    TextRenderable(text, TextRenderableConfig().apply(config))

@Deprecated("Use Renderable.text with a config block instead")
fun Renderable.Companion.text(
    text: String,
    scale: Double = 1.0,
    color: Color = Color.WHITE,
    horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
    verticalAlign: VerticalAlignment = VerticalAlignment.CENTER,
): StringRenderable = Renderable.text(text) {
    this.scale = scale
    this.color = color
    this.horizontalAlign = horizontalAlign
    this.verticalAlign = verticalAlign
}

@Deprecated("Use Renderable.text with a config block instead")
fun Renderable.Companion.text(
    scale: Double = 1.0,
    color: Color = Color.WHITE,
    horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
    verticalAlign: VerticalAlignment = VerticalAlignment.CENTER,
    builder: StringBuilder.() -> Unit = {},
): StringRenderable = Renderable.text(buildString(builder)) {
    this.scale = scale
    this.color = color
    this.horizontalAlign = horizontalAlign
    this.verticalAlign = verticalAlign
}

@Deprecated("Use Renderable.text with a config block instead")
fun Renderable.Companion.text(
    text: Component,
    scale: Double = 1.0,
    color: Color = Color.WHITE,
    horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
    verticalAlign: VerticalAlignment = VerticalAlignment.CENTER,
): TextRenderable = Renderable.text(text) {
    this.scale = scale
    this.color = color
    this.horizontalAlign = horizontalAlign
    this.verticalAlign = verticalAlign
}

abstract class ScaledTextRenderable internal constructor(private val config: TextRenderableConfig) : Renderable {
    val scale: Double = config.scale
    val color: Color = config.color

    protected val inverseScale = 1 / scale
    protected val lineHeight = (9 * scale).toInt() + 1
    protected abstract val textWidth: Int

    override val width by lazy { (textWidth * scale).toInt() + 1 }
    override val height get() = lineHeight
    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign
}

class StringRenderable internal constructor(
    val text: String,
    config: TextRenderableConfig,
) : ScaledTextRenderable(config) {
    override val textWidth get() = Minecraft.getInstance().font.width(text)

    @Deprecated("Use Renderable.text instead")
    internal constructor(
        text: String,
        scale: Double = 1.0,
        color: Color = Color.WHITE,
        horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
        verticalAlign: VerticalAlignment = VerticalAlignment.CENTER,
    ) : this(
        text,
        TextRenderableConfig().apply {
            this.scale = scale
            this.color = color
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        },
    )

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        RenderableUtils.renderString(text, scale, color, inverseScale)
    }

    companion object {
        fun from(text: String) = Renderable.text(text)
    }
}

class TextRenderable internal constructor(
    val text: Component,
    config: TextRenderableConfig,
) : ScaledTextRenderable(config) {
    override val textWidth get() = Minecraft.getInstance().font.width(text)

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        RenderableUtils.renderString(text, scale, color, inverseScale)
    }
}

open class TextRenderableConfig : AlignmentConfig by DefaultAlignment(verticalAlign = VerticalAlignment.CENTER) {
    var scale: Double = 1.0
    var color: Color = Color.WHITE
}
