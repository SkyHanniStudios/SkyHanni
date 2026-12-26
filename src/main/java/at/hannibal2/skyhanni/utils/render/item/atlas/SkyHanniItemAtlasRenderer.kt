package at.hannibal2.skyhanni.utils.render.item.atlas

import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
import at.hannibal2.skyhanni.utils.render.item.SkyHanniGuiItemRenderState
import at.hannibal2.skyhanni.utils.render.item.SkyHanniItemRenderContext
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.renderer.state.gui.GuiRenderState

internal class SkyHanniItemAtlasRenderer(
    private val sizePixels: Int,
    private val colorTextureView: GpuTextureView,
    private val depthTextureView: GpuTextureView,
    private val colorTexture: GpuTexture,
    private val depthTexture: GpuTexture,
) {
    fun renderItemToAtlas(
        context: SkyHanniItemRenderContext,
        shState: SkyHanniGuiItemRenderState,
        slotX: Int,
        slotY: Int,
        pixelSize: Int,
    ) {
        context.setOrthoProjection(sizePixels)
        RenderSystem.enableScissorForRenderTypeDraws(
            slotX, sizePixels - slotY - pixelSize, pixelSize, pixelSize,
        )
        shState.renderItemToTexture(
            context,
            colorTextureView = colorTextureView,
            depthTextureView = depthTextureView,
            centerX = slotX.toFloat() + pixelSize / 2.0f,
            centerY = slotY.toFloat() + pixelSize / 2.0f,
            pixelSize = pixelSize,
        )
        RenderSystem.disableScissorForRenderTypeDraws()
    }

    fun submitBlitForState(
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        entry: SkyHanniItemAtlasEntry,
    ) {
        val span = entry.pixelSize.toFloat() / sizePixels
        state.submitBlit(guiRenderState, colorTextureView, u0 = entry.u, u1 = entry.u + span, v0 = entry.v, v1 = entry.v - span)
    }

    fun clearSlot(x: Int, y: Int, size: Int) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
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
        )
    }
}
