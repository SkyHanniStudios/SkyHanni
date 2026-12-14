package at.hannibal2.skyhanni.utils.render.texture

import at.hannibal2.skyhanni.test.command.ErrorManager
import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.textures.FilterMode
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.TextureProvider
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.resources.ResourceManager
import java.awt.image.BufferedImage
import java.nio.file.Path

abstract class SkyHanniTextureProvider(val identifier: Identifier) :
    TextureProvider<SkyHanniTextureProvider.NoResources, TextureResources> {

    object NoResources : TextureProvider.IntermediaryResources {
        override fun close() = Unit
    }

    private val textureManager get() = Minecraft.getInstance().textureManager

    protected abstract fun create(): TextureResources

    protected open fun release(handle: TextureResources) = handle.close()

    fun register() = textureManager.registerProvider(identifier, this)

    final override fun prepareState(resourceManager: ResourceManager, id: Identifier) = NoResources

    final override fun missingState() = NoResources

    final override fun createTexture(state: NoResources, id: Identifier): TextureResources = create()

    final override fun releaseTexture(texture: TextureResources) = release(texture)

    final override fun dumpContents(id: Identifier, outputDirectory: Path, texture: TextureResources) =
        texture.dumpContents(id, outputDirectory)
}

class SkyHanniImageTexture(
    identifier: Identifier,
    private val filter: FilterMode = FilterMode.NEAREST,
) : SkyHanniTextureProvider(identifier) {

    @Volatile
    private var image: BufferedImage? = null

    fun update(newImage: BufferedImage) {
        image = newImage
        register()
    }

    override fun create(): TextureResources {
        val source = image ?: ErrorManager.skyHanniError("No image set for texture $identifier")
        return NativeImage(source.width, source.height, false).use { native ->
            for (y in 0 until source.height) {
                for (x in 0 until source.width) {
                    native.setPixel(x, y, source.getRGB(x, y))
                }
            }
            TextureResources.from2dImage(identifier::toString, native, RenderSystem.getSamplerCache().getRepeat(filter))
        }
    }
}
