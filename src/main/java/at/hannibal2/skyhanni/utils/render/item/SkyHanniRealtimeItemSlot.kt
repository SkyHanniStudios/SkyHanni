package at.hannibal2.skyhanni.utils.render.item

import net.minecraft.client.renderer.state.gui.GuiRenderState

internal class SkyHanniRealtimeItemSlot(val slotSize: Int) : SkyHanniAbstractItemTexture() {
    // Frame the pool last handed this slot out; used for idle eviction
    var lastUsedFrame = -1

    init {
        allocateTextures(slotSize, "SkyHanni realtime item")
    }

    fun render(
        context: SkyHanniItemRenderContext,
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
    ) {
        val colorTextureView = textureView ?: return
        val depthTextureView = depthTextureView ?: return

        // Clear before rendering
        clearTextures()
        context.setOrthoProjection(slotSize)

        state.renderItemToTexture(
            context,
            colorTextureView,
            depthTextureView,
            centerX = slotSize / 2.0f,
            centerY = slotSize / 2.0f,
            pixelSize = slotSize,
        )

        // renderItemToTexture leaves no output override behind, so the blit lands in the GUI target
        // u/v: full slot occupies [0,1] x [0,1] in the per-item texture
        state.submitBlit(guiRenderState, colorTextureView, u0 = 0f, u1 = 1f, v0 = 1f, v1 = 0f)
    }
}
