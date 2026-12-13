package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.utils.FakePlayer
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.world.entity.LivingEntity
import org.joml.Matrix3x2f
import java.awt.Color

open class FakePlayerRenderable(
    protected val player: FakePlayer,
    open val config: FakePlayerRenderableConfig,
) : Renderable {

    override val width get() = config.width + 2 * config.padding
    override val height get() = config.height + 2 * config.padding
    override val horizontalAlign = HorizontalAlignment.LEFT
    override val verticalAlign = VerticalAlignment.TOP

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) = drawPlayer(mouseOffsetX, mouseOffsetY)

    protected fun drawPlayer(mouseOffsetX: Int, mouseOffsetY: Int) {
        config.color?.let { RenderLivingEntityHelper.setEntityColor(player, it, config.colorCondition) }
        val mouse = Renderable.currentRenderPassMousePosition ?: return
        DrawContextUtils.pushPop {
            val peeked = DrawContextUtils.drawContext.pose().get(Matrix3x2f())
            val translationX = peeked.m20().toInt()
            val translationY = peeked.m21().toInt()
            val averageScale = (peeked.m00() + peeked.m11()) / 2
            val adjustedPadding = (config.padding * averageScale).toInt()
            val adjustedWidth = (width * averageScale).toInt()
            val adjustedHeight = (height * averageScale).toInt()
            drawEntityWithoutScissor(
                DrawContextUtils.drawContext,
                adjustedPadding + translationX,
                adjustedPadding + translationY,
                adjustedPadding + adjustedWidth + translationX,
                adjustedPadding + adjustedHeight + translationY,
                (config.entityScale * averageScale).toInt(),
                0.0625f * averageScale,
                if (config.followMouse) (mouse.first - mouseOffsetX.toFloat()) * averageScale + translationX else config.eyesX,
                if (config.followMouse) (mouse.second - mouseOffsetY.toFloat()) * averageScale + translationY else config.eyesY,
                player,
            )
        }
    }
}

open class FakePlayerRenderableConfig {
    var followMouse: Boolean = false
    var eyesX: Float = 0f
    var eyesY: Float = 0f
    var width: Int = 50
    var height: Int = 100
    var entityScale: Int = 30
    var padding: Int = 5
    var color: Color? = null
    var colorCondition: () -> Boolean = { true }
}

fun Renderable.Companion.fakePlayer(
    player: FakePlayer,
    config: FakePlayerRenderableConfig.() -> Unit = {},
) = FakePlayerRenderable(player, FakePlayerRenderableConfig().apply(config))

internal fun drawEntityWithoutScissor(
    guiGraphics: GuiGraphicsExtractor,
    x1: Int,
    y1: Int,
    x2: Int,
    y2: Int,
    size: Int,
    scale: Float,
    mouseX: Float,
    mouseY: Float,
    entity: LivingEntity,
) {
    InventoryScreen.extractEntityInInventoryFollowsMouse(guiGraphics, x1, y1, x2, y2, size, scale, mouseX, mouseY, entity)
}
