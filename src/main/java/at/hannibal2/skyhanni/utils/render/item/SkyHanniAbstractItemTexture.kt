package at.hannibal2.skyhanni.utils.render.item

import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.renderer.texture.AbstractTexture

abstract class SkyHanniAbstractItemTexture : AbstractTexture(), AutoCloseable {
    companion object {
        const val CLEAR_DEPTH = 0.0
    }

    private var target: TextureTarget? = null

    protected val depthTexture: GpuTexture? get() = target?.getDepthTexture()
    protected val depthTextureView: GpuTextureView? get() = target?.getDepthTextureView()

    protected fun allocateTextures(size: Int, label: String) {
        val target = TextureTarget(
            label,
            size,
            size,
            //? if >= 26.3 {
            GpuFormat.RGBA8_UNORM,
            GpuFormat.D32_FLOAT,
            //?} else {
            /*true,
            GpuFormat.RGBA8_UNORM,
            *///?}
        )
        this.target = target
        texture = target.getColorTexture()
        textureView = target.getColorTextureView()
        clearTextures()
    }

    protected fun clearTextures() {
        val color = texture ?: return
        val depth = depthTexture ?: return
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
            color,
            GuiRenderer.CLEAR_COLOR,
            depth,
            CLEAR_DEPTH,
        )
    }

    override fun close() {
        target?.destroyBuffers()
        target = null
        texture = null
        textureView = null
    }
}
