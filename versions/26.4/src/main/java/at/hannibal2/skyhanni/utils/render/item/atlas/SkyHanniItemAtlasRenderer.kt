package at.hannibal2.skyhanni.utils.render.item.atlas

import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
import at.hannibal2.skyhanni.utils.render.item.SkyHanniGuiItemRenderState
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.asTextureSetup
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.setOrthoProjection
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.commands.RenderPass
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.renderer.ProjectionMatrixBuffer
import net.minecraft.client.renderer.RenderPassLayouts
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import java.util.Optional
import java.util.OptionalDouble
import kotlin.math.roundToInt

@Suppress("UNUSED", "UnusedPrivateProperty")
internal class SkyHanniItemAtlasRenderer(
    private val sizePixels: Int,
    private val colorTextureView: GpuTextureView,
    private val depthTextureView: GpuTextureView,
    // TODO remove when we drop 26.2/3 support
    private val colorTexture: GpuTexture,
    // TODO remove when we drop 26.2/3 support
    private val depthTexture: GpuTexture,
) {
    fun render(
        projectionBuffer: ProjectionMatrixBuffer,
        block: () -> Unit,
    ) {
        projectionBuffer.setOrthoProjection(sizePixels.toFloat())
        block()
    }

    fun renderItemToAtlas(
        shState: SkyHanniGuiItemRenderState,
        slotX: Int,
        slotY: Int,
        pixelSize: Int,
        submitNodeStorage: SubmitNodeStorage,
        featureRenderDispatcher: FeatureRenderDispatcher,
    ) {
        shState.renderItemToTexture(
            submitNodeStorage,
            featureRenderDispatcher,
            colorTextureView = colorTextureView,
            depthTextureView = depthTextureView,
            centerX = slotX.toFloat() + pixelSize / 2.0f,
            centerY = slotY.toFloat() + pixelSize / 2.0f,
            pixelSize = pixelSize,
            renderArea = RenderPass.RenderArea(slotX, sizePixels - slotY - pixelSize, pixelSize, pixelSize),
        )
    }

    fun submitBlitForState(
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        entry: SkyHanniItemAtlasEntry,
    ) = submitBlitRenderState(state, entry.u, entry.v, entry.pixelSize, guiRenderState)

    private fun submitBlitRenderState(
        shState: SkyHanniGuiItemRenderState,
        u: Float,
        v: Float,
        pixelSize: Int,
        guiRenderState: GuiRenderState,
    ) {
        val size = sizePixels.toFloat()
        val slotF = pixelSize.toFloat()
        val u1 = u + slotF / size
        val v1 = v + (-slotF) / size
        guiRenderState.addBlitToCurrentLayer(
            BlitRenderState(
                SkyHanniRenderPipeline.GUI_TEXTURED,
                colorTextureView.asTextureSetup(),
                shState.pose(),
                shState.x0(), shState.y0(), shState.x1(), shState.y1(),
                u, u1, v, v1,
                ((shState.alpha * 255).roundToInt() shl 24) or 0x00FFFFFF,
                shState.scissorArea(),
            ),
        )
    }

    fun clearSlot(x: Int, y: Int, size: Int) {
        RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            { "SkyHanni item atlas slot clear" },
            RenderPassLayouts.COLOR_DEPTH, colorTextureView,
            Optional.of(GuiRenderer.CLEAR_COLOR),
            depthTextureView,
            OptionalDouble.of(SkyHanniAbstractItemTexture.CLEAR_DEPTH),
            RenderPass.RenderArea(x, sizePixels - y - size, size, size),
        ).close()
    }
}
