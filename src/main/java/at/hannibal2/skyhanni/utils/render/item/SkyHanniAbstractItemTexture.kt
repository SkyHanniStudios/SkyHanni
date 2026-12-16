@file:Suppress("NoEmptyFile")

package at.hannibal2.skyhanni.utils.render.item

//? if < 26.4 {
/*import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.clearWithDepth
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.closeAndClear
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.renderer.texture.AbstractTexture

abstract class SkyHanniAbstractItemTexture : AbstractTexture(), AutoCloseable {

    companion object {
        const val CLEAR_DEPTH = 0.0
    }

    private var target: TextureTarget? = null

    protected val depthTexture: GpuTexture? get() = target?.getDepthTexture()
    protected val depthTextureView: GpuTextureView? get() = target?.getDepthTextureView()

    protected fun allocateTextures(size: Int, label: String) {
        //~ if 26.2 'GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT' -> 'true, GpuFormat.RGBA8_UNORM'
        target = TextureTarget(label, size, size, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT).apply {
            texture = getColorTexture()
            textureView = getColorTextureView()
            getDepthTexture()?.let { getColorTexture()?.clearWithDepth(it) }
        }
    }

    override fun close() {
        ::target.closeAndClear(TextureTarget::destroyBuffers)
        texture = null
        textureView = null
    }
}*/
//? }
