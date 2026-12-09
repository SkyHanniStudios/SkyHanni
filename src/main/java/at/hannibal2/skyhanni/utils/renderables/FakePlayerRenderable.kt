package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.utils.FakePlayer
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Pose
import org.joml.Matrix3x2f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.awt.Color
import kotlin.math.PI
import kotlin.math.atan

fun Renderable.Companion.fakePlayer(
    player: FakePlayer,
    followMouse: Boolean = false,
    eyesX: Float = 0f,
    eyesY: Float = 0f,
    width: Int = 50,
    height: Int = 100,
    entityScale: Int = 30,
    padding: Int = 5,
    color: Color? = null,
    colorCondition: () -> Boolean = { true },
) = object : Renderable {
    override val width = width + 2 * padding
    override val height = height + 2 * padding
    override val horizontalAlign = HorizontalAlignment.LEFT
    override val verticalAlign = VerticalAlignment.TOP

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        if (color != null) RenderLivingEntityHelper.setEntityColor(player, color, colorCondition)
        val mouse = currentRenderPassMousePosition ?: return
        DrawContextUtils.pushPop {
            val peeked = DrawContextUtils.drawContext.pose().get(Matrix3x2f())
            val translationX = peeked.m20().toInt()
            val translationY = peeked.m21().toInt()
            val averageScale = (peeked.m00() + peeked.m11()) / 2
            val adjustedPadding = (padding * averageScale).toInt()
            val adjustedWidth = (width * averageScale).toInt()
            val adjustedHeight = (height * averageScale).toInt()
            drawEntityWithoutScissor(
                DrawContextUtils.drawContext,
                adjustedPadding + translationX,
                adjustedPadding + translationY,
                adjustedPadding + adjustedWidth + translationX,
                adjustedPadding + adjustedHeight + translationY,
                (entityScale * averageScale).toInt(),
                0.0625f * averageScale,
                if (followMouse) (mouse.first - mouseOffsetX.toFloat()) * averageScale + translationX else eyesX,
                if (followMouse) (mouse.second - mouseOffsetY.toFloat()) * averageScale + translationY else eyesY,
                player,
            )
        }
    }
}

private fun drawEntityWithoutScissor(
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
    val state = Minecraft.getInstance().entityRenderDispatcher.getRenderer(entity).createRenderState(entity, 1f)
    state.shadowPieces.clear()
    state.outlineColor = 0
    val living = state as? LivingEntityRenderState
    living?.let {
        it.boundingBoxWidth /= it.scale
        it.boundingBoxHeight /= it.scale
        it.eyeHeight /= it.scale
        it.scale = 1f
    }
    val followScale = 0.025f
    val followDegrees = 20f
    val yOffset = state.boundingBoxHeight / 2f + scale
    val centerX = (x1 + x2) / 2f
    val centerY = (y1 + y2) / 2f + (yOffset - state.eyeHeight) * size
    val xAngle = atan((centerX - mouseX) * followScale)
    val yAngle = atan((centerY - mouseY) * followScale)
    val baseRotation = Quaternionf().rotateZ(PI.toFloat())
    val cameraRotation = Quaternionf().rotateX(yAngle * followDegrees * (PI / 180).toFloat())
    baseRotation.mul(cameraRotation)
    living?.let {
        it.bodyRot = 180f + xAngle * followDegrees
        it.yRot = xAngle * followDegrees
        it.xRot = if (it.pose != Pose.FALL_FLYING) -yAngle * followDegrees else 0f
    }
    guiGraphics.entity(state, size.toFloat(), Vector3f(0f, yOffset, 0f), baseRotation, cameraRotation, x1, y1, x2, y2)
}
