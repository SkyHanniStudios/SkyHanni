package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.utils.render.texture.SkyHanniImageTexture
import net.minecraft.resources.Identifier
import java.awt.image.BufferedImage

class BetterContainersTexture(val identifier: Identifier) {
    private val texture = SkyHanniImageTexture(identifier)

    var ready = false
        private set

    val needsUpload = false

    fun update(image: BufferedImage) {
        texture.update(image)
        ready = true
    }

    fun reset() {
        ready = false
    }
}
