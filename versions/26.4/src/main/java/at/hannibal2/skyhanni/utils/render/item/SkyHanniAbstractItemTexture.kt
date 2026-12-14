package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.clearWithDepth
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.closeAndClear
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView

abstract class SkyHanniAbstractItemTexture : AutoCloseable {

    companion object {
        const val CLEAR_DEPTH = 0.0
    }

    private var target: TextureTarget? = null

    protected val texture: GpuTexture? get() = target?.getColorTexture()
    protected val textureView: GpuTextureView? get() = target?.getColorTextureView()
    protected val depthTexture: GpuTexture? get() = target?.getDepthTexture()
    protected val depthTextureView: GpuTextureView? get() = target?.getDepthTextureView()

    protected fun allocateTextures(size: Int, label: String) {
        target = TextureTarget(label, size, size, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT).apply {
            getDepthTexture()?.let { getColorTexture()?.clearWithDepth(it) }
        }
    }

    override fun close() = ::target.closeAndClear(TextureTarget::destroyBuffers)
}
