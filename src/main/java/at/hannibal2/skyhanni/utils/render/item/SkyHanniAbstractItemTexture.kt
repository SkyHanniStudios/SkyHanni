@file:Suppress("NoEmptyFile")

package at.hannibal2.skyhanni.utils.render.item

//? if < 26.4 {
/*import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.clearWithDepth
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.closeAndClear
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.renderer.texture.AbstractTexture

abstract class SkyHanniAbstractItemTexture : AbstractTexture(), AutoCloseable {

    companion object {
        const val CLEAR_DEPTH = 0.0
    }

    protected var depthTexture: GpuTexture? = null
    protected var depthTextureView: GpuTextureView? = null
    private val usageInt = GpuTexture.USAGE_RENDER_ATTACHMENT or GpuTexture.USAGE_COPY_DST

    protected fun allocateTextures(
        size: Int,
        label: String,
        colorUsage: Int = GpuTexture.USAGE_RENDER_ATTACHMENT or GpuTexture.USAGE_TEXTURE_BINDING or GpuTexture.USAGE_COPY_DST,
    ) = with(RenderSystem.getDevice()) {
        val color = createTexture(label, colorUsage, GpuFormat.RGBA8_UNORM, size, size, 1, 1)
        val depth = createTexture("$label depth", usageInt, GpuFormat.D32_FLOAT, size, size, 1, 1)
        texture = color
        textureView = createTextureView(color)
        depthTexture = depth
        depthTextureView = createTextureView(depth)
        color.clearWithDepth(depth)
    }

    override fun close() {
        ::textureView.closeAndClear()
        ::texture.closeAndClear()
        ::depthTextureView.closeAndClear()
        ::depthTexture.closeAndClear()
    }
}*/
//? }
