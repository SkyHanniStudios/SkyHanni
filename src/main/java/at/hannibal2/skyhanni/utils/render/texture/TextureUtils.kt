package at.hannibal2.skyhanni.utils.render.texture

import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
import com.mojang.blaze3d.ProjectionType
import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.client.renderer.Projection
import net.minecraft.client.renderer.ProjectionMatrixBuffer
import java.awt.image.BufferedImage
import kotlin.reflect.KMutableProperty0

object TextureUtils {
    private const val ORTHO_NEAR = -1000f
    private const val ORTHO_FAR = 1000f

    internal fun <T : Any> KMutableProperty0<T?>.closeAndClear(close: (T) -> Unit) {
        get()?.let(close)
        set(null)
    }

    internal fun <T : AutoCloseable> KMutableProperty0<T?>.closeAndClear() = closeAndClear(AutoCloseable::close)

    fun repeatSampler(filter: FilterMode = FilterMode.NEAREST) = RenderSystem.getSamplerCache().getRepeat(filter)

    fun GpuTextureView.asTextureSetup(): TextureSetup = TextureSetup.singleTexture(this, repeatSampler())

    fun GpuTexture.clearWithDepth(depth: GpuTexture) = RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
        this,
        GuiRenderer.CLEAR_COLOR,
        depth,
        SkyHanniAbstractItemTexture.CLEAR_DEPTH,
    )

    fun ProjectionMatrixBuffer.setOrthoProjection(size: Float) = RenderSystem.setProjectionMatrix(
        getBuffer(Projection().apply { setupOrtho(ORTHO_NEAR, ORTHO_FAR, size, size, true) }),
        ProjectionType.ORTHOGRAPHIC,
    )

    fun NativeImage.setPixels(image: BufferedImage) = apply {
        for (y in 0 until image.height) {
            for (x in 0 until image.width) setPixel(x, y, image.getRGB(x, y))
        }
    }

    fun BufferedImage.toNativeImage() = NativeImage(NativeImage.Format.RGBA, width, height, false).setPixels(this)
}
