package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.asTextureSetup
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.clearWithDepth
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.setOrthoProjection
import com.mojang.renderpearl.api.textures.GpuTexture
import net.minecraft.client.renderer.ProjectionMatrixBuffer
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import kotlin.math.roundToInt

internal class SkyHanniRealtimeItemSlot(val slotSize: Int) : SkyHanniAbstractItemTexture() {
    // Frame the pool last handed this slot out; used for idle eviction
    var lastUsedFrame = -1

    init {
        allocate(slotSize)
    }

    private fun allocate(size: Int) {
        allocateTextures(
            size, "SkyHanni realtime item", "SkyHanni realtime item depth",
            GpuTexture.USAGE_RENDER_ATTACHMENT or GpuTexture.USAGE_TEXTURE_BINDING or GpuTexture.USAGE_COPY_DST,
        )
    }

    fun render(
        context: SkyHanniItemRenderContext,
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        projectionBuffer: ProjectionMatrixBuffer,
    ) {
        val colorTexture = texture ?: return
        val colorTextureView = textureView ?: return
        val depthTexture = depthTexture ?: return
        val depthTextureView = depthTextureView ?: return

        // Clear before rendering
        colorTexture.clearWithDepth(depthTexture)
        projectionBuffer.setOrthoProjection(slotSize.toFloat())

        state.renderItemToTexture(
            context.submitNodeStorage,
            context.featureRenderDispatcher,
            colorTextureView,
            depthTextureView,
            centerX = slotSize / 2.0f,
            centerY = slotSize / 2.0f,
            pixelSize = slotSize,
        )

        // renderItemToTexture leaves no output override behind, so the blit lands in the GUI target
        submitBlit(state, guiRenderState)
    }

    private fun submitBlit(
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
    ) {
        val colorTextureView = textureView ?: return
        // u/v: full slot occupies [0,1] x [0,1] in the per-item texture
        guiRenderState.addBlitToCurrentLayer(
            BlitRenderState(
                SkyHanniRenderPipeline.GUI_TEXTURED,
                colorTextureView.asTextureSetup(),
                state.pose(),
                state.x0(),
                state.y0(),
                state.x1(),
                state.y1(),
                0f,
                1f,
                1f,
                0f,
                ((state.alpha * 255).roundToInt() shl 24) or 0x00FFFFFF,
                state.scissorArea(),
            ),
        )
    }
}
