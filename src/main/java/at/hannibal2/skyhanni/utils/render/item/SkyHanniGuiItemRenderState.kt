package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.utils.ItemUtils.getSkullOwner
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.render.PoseStackUtils.mulPose
import at.hannibal2.skyhanni.utils.render.item.atlas.SkyHanniAnimatedAtlasKey
import at.hannibal2.skyhanni.utils.render.item.atlas.SkyHanniAtlasKey
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiItemRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.util.ARGB
import net.minecraft.util.LightCoordsUtil.FULL_BRIGHT
import net.minecraft.world.phys.Vec3
import org.joml.Matrix3x2f

//? if >= 26.3 {
import org.joml.Vector4fc
import java.util.Optional
import java.util.OptionalDouble
import java.util.function.Supplier
//?}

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
    private val trackingState = guiItemRenderState.itemStackRenderState().apply {
        val itemStack = this@SkyHanniGuiItemRenderState.itemStack
        itemStack.getSkullTexture()?.let { appendModelIdentityElement(it) }
        itemStack.getSkullOwner()?.let { appendModelIdentityElement(it) }
        appendModelIdentityElement(rotationVector)
        // stableId intentionally NOT in modelIdentity. atlas key equality already excludes it,
        // and including it here prevents cache hits for static items across frames.
        frameNumber?.let { appendModelIdentityElement(it) }
        if (rotationVector != Vec3.ZERO || frameNumber != null) setAnimated()
    }
    val atlasKey by lazy {
        val baseKey = SkyHanniAtlasKey(
            item = itemStack.getItem().toString(),
            modelIdentity = trackingState.modelIdentity,
            rotationVector = rotationVector,
        )
        if (trackingState.isAnimated) SkyHanniAnimatedAtlasKey(baseKey, frameNumber ?: 0)
        else baseKey
    }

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

    fun isAnimated(): Boolean = trackingState.isAnimated
    private fun setAnimated() = trackingState.setAnimated()

    internal fun submitBlit(
        guiRenderState: GuiRenderState,
        textureView: GpuTextureView,
        u0: Float,
        u1: Float,
        v0: Float,
        v1: Float,
    ) = guiRenderState.addBlitToCurrentLayer(
        BlitRenderState(
            RenderPipelines.GUI_TEXTURED,
            TextureSetup.singleTexture(textureView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
            pose(),
            x0, y0, x1, y1,
            u0, u1, v0, v1,
            ARGB.white(alpha),
            scissorArea(),
        ),
    )

    internal fun renderItemToTexture(
        context: SkyHanniItemRenderContext,
        colorTextureView: GpuTextureView,
        depthTextureView: GpuTextureView,
        centerX: Float,
        centerY: Float,
        pixelSize: Int,
    ) {
        val ps = PoseStack()
        ps.translate(centerX, centerY, 0.0f)

        val f = pixelSize.toFloat()
        ps.scale(f, -f, f)

        val rotated = ps.mulPose(rotationVector)
        ps.translate(0.0f, 0.03f, 0.125f)

        Minecraft.getInstance().gameRenderer.lighting().setupFor(
            if (trackingState.usesBlockLight()) Lighting.Entry.ITEMS_3D else Lighting.Entry.ITEMS_FLAT,
        )
        if (rotated) setAnimated()

        //? if 26.2 {
        /*RenderSystem.outputColorTextureOverride = colorTextureView
        RenderSystem.outputDepthTextureOverride = depthTextureView
        *///?}

        val submitNodeStorage = context.submitNodeStorage
        val featureRenderDispatcher = context.featureRenderDispatcher
        trackingState.submit(ps, submitNodeStorage, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0)
        //? if >= 26.3 {
        featureRenderDispatcher.prepareFrame(submitNodeStorage).use { frame ->
            RenderSystem.getDevice()
                .createCommandEncoder()
                .createRenderPass(
                    Supplier { "SkyHanni Item to GUI item atlas" },
                    colorTextureView,
                    Optional.empty<Vector4fc>(),
                    depthTextureView,
                    OptionalDouble.empty(),
                )
                .use { renderPass ->
                    RenderSystem.bindDefaultUniforms(renderPass)
                    FeatureRenderDispatcher.renderAllFeatures(renderPass, frame)
                }
        }
        //?} else {
        /*featureRenderDispatcher.renderAllFeatures(submitNodeStorage)
        RenderSystem.outputColorTextureOverride = null
        RenderSystem.outputDepthTextureOverride = null
        *///?}
    }
}
