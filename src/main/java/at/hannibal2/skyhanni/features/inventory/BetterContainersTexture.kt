package at.hannibal2.skyhanni.features.inventory

//? if < 26.4 {
/*import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.Identifier
import java.awt.image.BufferedImage

class BetterContainersTexture(val identifier: Identifier) {
    private var native: NativeImage? = null
    private var backed: DynamicTexture? = null

    var ready = false
        private set

    val needsUpload get() = backed == null

    fun update(image: BufferedImage) {
        val native = native
        val backed = backed
        if (native == null || backed == null) {
            upload(image)
        } else {
            native.setPixels(image)
            backed.upload()
        }
        ready = true
    }

    fun reset() {
        ready = false
        backed = null
        native = null
    }

    private fun upload(image: BufferedImage) {
        val native = NativeImage(NativeImage.Format.RGBA, image.width, image.height, false)
        native.setPixels(image)
        val backed = DynamicTexture(::toString, native)
        Minecraft.getInstance().textureManager.register(identifier, backed)
        this.native = native
        this.backed = backed
    }

    private fun NativeImage.setPixels(image: BufferedImage) {
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                setPixel(x, y, image.getRGB(x, y))
            }
        }
    }
}*/
//? }
