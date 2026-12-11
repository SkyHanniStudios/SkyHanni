package at.hannibal2.skyhanni.utils.render.item

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.GuiRenderer
//? if < 26.4
//import net.minecraft.client.renderer.texture.AbstractTexture

//~ if < 26.4 ': AutoCloseable {' -> ': AbstractTexture(), AutoCloseable {'
abstract class SkyHanniAbstractItemTexture : AutoCloseable {

    companion object {
        const val CLEAR_DEPTH = 0.0
    }

    //? if >= 26.4 {
    protected var texture: GpuTexture? = null
    protected var textureView: GpuTextureView? = null
    //? }
    protected var depthTexture: GpuTexture? = null
    protected var depthTextureView: GpuTextureView? = null
    private val usageInt = GpuTexture.USAGE_RENDER_ATTACHMENT or GpuTexture.USAGE_COPY_DST

    @Suppress("UnsafeCallOnNullableType")
    protected fun allocateTextures(
        size: Int,
        colorLabel: String,
        depthLabel: String,
        colorUsage: Int,
    ) {
        val device = RenderSystem.getDevice()
        texture = device.createTexture(colorLabel, colorUsage, GpuFormat.RGBA8_UNORM, size, size, 1, 1)
        textureView = device.createTextureView(texture!!)
        depthTexture = device.createTexture(depthLabel, usageInt, GpuFormat.D32_FLOAT, size, size, 1, 1)
        depthTextureView = device.createTextureView(depthTexture!!)
        device.createCommandEncoder().clearColorAndDepthTextures(
            texture!!,
            GuiRenderer.CLEAR_COLOR,
            depthTexture!!,
            CLEAR_DEPTH,
        )
    }

    override fun close() {
        textureView?.close()
        textureView = null
        texture?.close()
        texture = null
        depthTextureView?.close()
        depthTextureView = null
        depthTexture?.close()
        depthTexture = null
    }
}
