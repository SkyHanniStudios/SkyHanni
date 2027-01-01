package at.hannibal2.skyhanni.utils.render.texture

import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.gui.render.TextureSetup
import java.awt.image.BufferedImage

object TextureUtils {
    fun repeatSampler(filter: FilterMode = FilterMode.NEAREST) = RenderSystem.getSamplerCache().getRepeat(filter)

    fun GpuTextureView.asTextureSetup(): TextureSetup = TextureSetup.singleTexture(this, repeatSampler())

    fun NativeImage.setPixels(image: BufferedImage) = apply {
        for (y in 0 until image.height) {
            for (x in 0 until image.width) setPixel(x, y, image.getRGB(x, y))
        }
    }

    fun BufferedImage.toNativeImage() = NativeImage(NativeImage.Format.RGBA, width, height, false).setPixels(this)
}
