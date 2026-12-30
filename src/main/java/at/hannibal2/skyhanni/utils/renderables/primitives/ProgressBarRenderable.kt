package at.hannibal2.skyhanni.utils.renderables.primitives

import at.hannibal2.skyhanni.config.features.skillprogress.SkillProgressBarConfig.TexturedBar.UsedTexture
import at.hannibal2.skyhanni.utils.ColorUtils
import at.hannibal2.skyhanni.utils.ColorUtils.darker
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.createResourceLocation
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderLayers
import at.hannibal2.skyhanni.utils.renderables.Renderable
import net.minecraft.client.renderer.RenderPipelines
import java.awt.Color

/**
 * With a texture, [percent] is the filled width in pixels. Without one it goes from 0 to 1.
 */
class ProgressBarRenderable internal constructor(
    private val percent: Double,
    private val config: ProgressBarRenderableConfig,
) : Renderable {
    override val width get() = config.width
    override val height get() = config.height
    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        val texture = config.texture ?: return renderPlain()
        if (texture == UsedTexture.MATCH_PACK) renderPackSprite(mouseOffsetX, mouseOffsetY)
        else renderTexture(texture, mouseOffsetX, mouseOffsetY)
    }

    private fun renderPlain() {
        val progress = (1.0 + percent * (width - 2.0)).toInt()
        val color = ColorUtils.blendRGB(config.startColor, config.endColor, percent)
        val background = if (config.useChroma) Color.GRAY.darker() else color
        GuiRenderUtils.drawRect(0, 0, width, height, 0xFF43464B.toInt())
        GuiRenderUtils.drawRect(1, 1, width - 1, height - 1, background.darker(0.2).rgb)
        if (config.useChroma) {
            DrawContextUtils.drawContext.fill(SkyHanniRenderLayers.getChromaStandard(), 1, 1, progress, height - 1, color.rgb)
        } else {
            GuiRenderUtils.drawRect(1, 1, progress, height - 1, color.rgb)
        }
    }

    private fun progressPipeline() = if (config.useChroma) SkyHanniRenderLayers.getChromaTextured() else RenderPipelines.GUI_TEXTURED

    private fun renderPackSprite(mouseOffsetX: Int, mouseOffsetY: Int) {
        DrawContextUtils.drawContext.blitSprite(
            RenderPipelines.GUI_TEXTURED, createResourceLocation("hud/experience_bar_background"),
            mouseOffsetX, mouseOffsetY, width, height,
        )
        DrawContextUtils.drawContext.blitSprite(
            progressPipeline(), createResourceLocation("hud/experience_bar_progress"),
            width, height, 0, 0, mouseOffsetX, mouseOffsetY, percent.toInt(), height,
        )
    }

    private fun renderTexture(texture: UsedTexture, mouseOffsetX: Int, mouseOffsetY: Int) {
        val location = createResourceLocation(texture.path)
        val progress = percent.toInt()
        DrawContextUtils.drawContext.blit(
            RenderPipelines.GUI_TEXTURED, location,
            mouseOffsetX, mouseOffsetY, 0f, 0f, width, height, 182, 5, 256, 256, -1,
        )
        DrawContextUtils.drawContext.blit(
            progressPipeline(), location,
            mouseOffsetX, mouseOffsetY, 0f, 5f, progress, height, progress, 5, 256, 256, -1,
        )
    }

    companion object {
        fun Renderable.Companion.progressBar(percent: Double, config: ProgressBarRenderableConfig.() -> Unit): Renderable =
            ProgressBarRenderable(percent, ProgressBarRenderableConfig().apply(config))
    }
}

class ProgressBarRenderableConfig {
    var startColor: Color = Color(255, 0, 0)
    var endColor: Color = Color(0, 255, 0)
    var useChroma: Boolean = false
    var texture: UsedTexture? = null
    var width: Int = 182
    var height: Int = 5
    var horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT
    var verticalAlign: VerticalAlignment = VerticalAlignment.TOP
}
