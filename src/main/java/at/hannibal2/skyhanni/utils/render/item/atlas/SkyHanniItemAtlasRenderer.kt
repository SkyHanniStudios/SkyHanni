package at.hannibal2.skyhanni.utils.render.item.atlas

import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
import at.hannibal2.skyhanni.utils.render.item.SkyHanniGuiItemRenderState
import com.mojang.blaze3d.ProjectionType
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.commands.RenderPass
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.Projection
import net.minecraft.client.renderer.ProjectionMatrixBuffer
//? if >= 26.4
import net.minecraft.client.renderer.RenderPassLayouts
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import java.util.Optional
import java.util.OptionalDouble
import java.util.function.Supplier
import kotlin.math.roundToInt

internal class SkyHanniItemAtlasRenderer(
    private val sizePixels: Int,
    private val colorTextureView: GpuTextureView,
    private val depthTextureView: GpuTextureView,
    private val colorTexture: GpuTexture,
    private val depthTexture: GpuTexture,
) {
    fun render(
        projectionBuffer: ProjectionMatrixBuffer,
        block: () -> Unit,
    ) {
        val size = sizePixels.toFloat()
        val bufferSlice = projectionBuffer.getBuffer(Projection().apply { setupOrtho(-1000f, 1000f, size, size, true) })
        RenderSystem.setProjectionMatrix(bufferSlice, ProjectionType.ORTHOGRAPHIC)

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
        //? if < 26.4
        //RenderSystem.enableScissorForRenderTypeDraws(slotX, sizePixels - slotY - pixelSize, pixelSize, pixelSize)
        shState.renderItemToTexture(
            submitNodeStorage,
            featureRenderDispatcher,
            colorTextureView = colorTextureView,
            depthTextureView = depthTextureView,
            centerX = slotX.toFloat() + pixelSize / 2.0f,
            centerY = slotY.toFloat() + pixelSize / 2.0f,
            pixelSize = pixelSize,
            //? if >= 26.4
            renderArea = RenderPass.RenderArea(slotX, sizePixels - slotY - pixelSize, pixelSize, pixelSize),
        )
        //? if < 26.4
        //RenderSystem.disableScissorForRenderTypeDraws()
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
                //~ if < 26.4 'GuiPipeline.TEXTURED' -> 'RenderPipelines.GUI_TEXTURED'
                GuiPipeline.TEXTURED,
                TextureSetup.singleTexture(colorTextureView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                shState.pose(),
                shState.x0(), shState.y0(), shState.x1(), shState.y1(),
                u, u1, v, v1,
                ((shState.alpha * 255).roundToInt() shl 24) or 0x00FFFFFF,
                shState.scissorArea(),
            ),
        )
    }

    fun clearSlot(x: Int, y: Int, size: Int) {
        //? if >= 26.4 {
        RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            { "SkyHanni item atlas slot clear" },
            RenderPassLayouts.COLOR_DEPTH, colorTextureView,
            Optional.of(GuiRenderer.CLEAR_COLOR),
            depthTextureView,
            OptionalDouble.of(SkyHanniAbstractItemTexture.CLEAR_DEPTH),
            RenderPass.RenderArea(x, sizePixels - y - size, size, size),
        ).close()
        //? } else {
        /*RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
            colorTexture,
            GuiRenderer.CLEAR_COLOR,
            depthTexture,
            SkyHanniAbstractItemTexture.CLEAR_DEPTH,
            x,
            sizePixels - y - size,
            size,
            size,
            //? if >= 26.3
            0,
        )*/
        //? }
    }
}
