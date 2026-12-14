package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.utils.render.texture.TextureUtils
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils.toNativeImage
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier
import java.awt.image.BufferedImage

class BetterContainersTexture(val identifier: Identifier) {
    private var resources: TextureResources? = null

    var ready = false
        private set

    val needsUpload = false

    fun update(image: BufferedImage) {
        val previous = resources
        resources = image.toNativeImage().use { native ->
            TextureResources.from2dImage(identifier::toString, native, TextureUtils.repeatSampler())
        }.also { Minecraft.getInstance().textureManager.registerProvider(identifier, ExternalTextureProvider(it)) }
        previous?.close()
        ready = true
    }

    fun reset() {
        ready = false
    }
}
