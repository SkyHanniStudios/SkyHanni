package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.render.PoseStackUtils.mulPose
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.GuiItemAtlas
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.SubmitNodeCollector
import net.minecraft.client.renderer.item.TrackingItemStackRenderState
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiItemRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3x2f
import kotlin.math.roundToInt

data class SkyHanniGuiItemRenderState(
    val itemStack: SafeItemStack,
    val guiItemRenderState: GuiItemRenderState,
    val x: Float,
    val y: Float,
    val rotationVector: Vec3,
    private val translationVec: Vec3,
    val scale: Float = 1f,
    // Adjusted scale must account for the GUI Scale from SH editor
    val adjustedScale: Float = 1f,
    private val passedStableId: Int? = null,
    private val frameNumber: Int? = null,
    val alpha: Float = 1f,
) : PictureInPictureRenderState {
    companion object {
        private var counter = 0
        fun nextStableId() = counter++
    }

    val stableId: Int = passedStableId?.takeIf { it >= 0 } ?: nextStableId()
    internal val itemStackRenderState: TrackingItemStackRenderState = guiItemRenderState.itemStackRenderState().apply {
        val itemStack = this@SkyHanniGuiItemRenderState.itemStack
        itemStack.getSkullTexture()?.let { appendModelIdentityElement(it) }
        itemStack.getSkullOwner()?.let { appendModelIdentityElement(it) }
        appendModelIdentityElement(rotationVector)
        // stableId intentionally NOT in modelIdentity. atlas key equality already excludes it,
        // and including it here prevents cache hits for static items across frames.
        frameNumber?.let { appendModelIdentityElement(it) }
    }

    // This rotation is used in the model identity, so settled rotated items can reuse their atlas slots without a redraw.
    // While it still moves, SkyHanniItemRenderCoordinator.prepare calls setAnimated() so the atlas redraws it every frame.
    private val animated = rotationVector != Vec3.ZERO || frameNumber != null || itemStackRenderState.isAnimated

    private val scaledSize = scale * GuiRenderer.DEFAULT_ITEM_SIZE
    private val x0 = x.toInt()
    private val x1 = (x + scaledSize).toInt()
    private val y0 = y.toInt()
    private val y1 = (y + scaledSize).toInt()

    override fun x0() = x0
    override fun x1() = x1
    override fun y0() = y0
    override fun y1() = y1

    override fun scale() = scaledSize
    override fun pose(): Matrix3x2f {
        val base = guiItemRenderState.pose()
        if (translationVec.y == 0.0 && translationVec.x == 0.0) return base
        return Matrix3x2f(base).translate(translationVec.x.toFloat(), translationVec.y.toFloat())
    }

    override fun scissorArea(): ScreenRectangle? = guiItemRenderState.scissorArea()
    override fun bounds(): ScreenRectangle? = guiItemRenderState.bounds()?.let { cb ->
        ScreenRectangle(
            (cb.position.x + translationVec.x).toInt(),
            (cb.position.y + translationVec.y).toInt(),
            (cb.width * adjustedScale).toInt(),
            (cb.height * adjustedScale).toInt(),
        )
    }

    fun isAnimated(): Boolean = animated

    internal fun pixelSize(guiScale: Int): Int =
        (GuiRenderer.DEFAULT_ITEM_SIZE * guiScale * adjustedScale).toInt().coerceAtLeast(1)

    internal fun submitBlit(guiRenderState: GuiRenderState, slot: GuiItemAtlas.SlotView) = guiRenderState.addBlitToCurrentLayer(
        BlitRenderState(
            RenderPipelines.GUI_TEXTURED,
            TextureSetup.singleTexture(slot.textureView(), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
            pose(),
            x0, y0, x1, y1,
            slot.u0(), slot.u1(), slot.v0(), slot.v1(),
            ((alpha * 255).roundToInt() shl 24) or 0x00FFFFFF,
            scissorArea(),
        ),
    )
}

class SkyHanniItemStackRenderState(private val rotationVector: Vec3) : TrackingItemStackRenderState() {
    override fun submit(
        poseStack: PoseStack,
        submitNodeCollector: SubmitNodeCollector,
        lightCoords: Int,
        overlayCoords: Int,
        outlineColor: Int,
    ) {
        poseStack.pushPose()
        poseStack.mulPose(rotationVector)
        poseStack.translate(0.0f, 0.03f, 0.125f)
        super.submit(poseStack, submitNodeCollector, lightCoords, overlayCoords, outlineColor)
        poseStack.popPose()
    }
}
