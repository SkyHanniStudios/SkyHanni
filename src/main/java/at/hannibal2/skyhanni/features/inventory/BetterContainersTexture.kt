@file:Suppress("NoEmptyFile")

package at.hannibal2.skyhanni.features.inventory

//? if < 26.4 {
/*import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.setPixels
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.toNativeImage
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.Identifier
import java.awt.image.BufferedImage

class BetterContainersTexture(val identifier: Identifier) {
    private var backing: Pair<NativeImage, DynamicTexture>? = null

    val ready get() = backing != null
    val needsUpload get() = !ready

    fun update(image: BufferedImage) = backing?.let { (native, texture) ->
        native.setPixels(image)
        texture.upload()
    } ?: upload(image)

    fun reset() {
        backing = null
    }

    private fun upload(image: BufferedImage) {
        backing = image.toNativeImage().let { it to DynamicTexture(::toString, it) }.also { (_, texture) ->
            Minecraft.getInstance().textureManager.register(identifier, texture)
        }
    }
}*/
//? }
