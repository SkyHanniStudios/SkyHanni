package at.hannibal2.skyhanni.utils.render.atlas

import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier

abstract class SkyHanniAbstractAtlas<K : Any, E : SkyHanniAbstractAtlasEntry> : SkyHanniAbstractItemTexture() {
    protected abstract val identifier: Identifier
    protected abstract val label: String

    private val textureManager get() = Minecraft.getInstance().textureManager

    protected var sizePixels = 0
        private set
    protected val entries = HashMap<K, E>()
    private var packer: SkyHanniAtlasBinPacker? = null

    protected fun ensureAllocated() {
        if (texture != null) return
        val size = 512.coerceAtMost(RenderSystem.getDevice().deviceInfo.limits().maxTextureSizeForFormat(GpuFormat.RGBA8_UNORM))
        sizePixels = size
        allocateTextures(size, label)
        packer = SkyHanniAtlasBinPacker(size)
        register()
        onAllocated()
    }

    private fun register() {
        val resources = TextureResources(texture ?: return, textureView ?: return, TextureUtils.repeatSampler())
        ChatUtils.debug("Registering SkyHanniAbstractAtlas $identifier")
        textureManager.registerProvider(identifier, ExternalTextureProvider(resources))
    }

    protected open fun onAllocated() {}

    internal fun tryInsert(size: Int): SkyHanniAtlasBinPacker.PackedNode? = packer?.insert(size)

    protected fun uvForSlot(slotX: Int, slotY: Int): Pair<Float, Float> {
        val u = slotX.toFloat() / sizePixels
        val v = (sizePixels - slotY).toFloat() / sizePixels
        return u to v
    }

    internal fun atlasDebugInfo(): List<String> = listOf(
        "identifier: $identifier",
        "hasTexture: ${texture != null}",
        "entryCount: ${entries.size}",
        "sizePixels: $sizePixels",
    )

    fun invalidate() {
        entries.clear()
        textureManager.release(identifier)
        close()
    }

    override fun close() {
        super.close()
        packer = null
    }
}
