package at.hannibal2.skyhanni.utils.render.atlas

import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.render.item.SkyHanniAbstractItemTexture
//? if >= 26.4
import at.hannibal2.skyhanni.utils.render.texture.SkyHanniTextureProvider
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.renderpearl.api.GpuFormat
//? if >= 26.4
import com.mojang.renderpearl.api.textures.FilterMode
import com.mojang.renderpearl.api.textures.GpuTexture
//? if >= 26.4
import net.minecraft.client.renderer.texture.TextureResources
import net.minecraft.resources.Identifier
//? if < 26.4 {
/*import com.mojang.blaze3d.platform.TextureUtil
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.Dumpable
import java.nio.file.Path*/
//? }

//~ if < 26.4 'SkyHanniAbstractItemTexture() {' -> 'SkyHanniAbstractItemTexture(), Dumpable {'
abstract class SkyHanniAbstractAtlas<K : Any, E : SkyHanniAbstractAtlasEntry> : SkyHanniAbstractItemTexture() {
    protected abstract val identifier: Identifier

    //? if >= 26.4 {
    private val provider by lazy {
        object : SkyHanniTextureProvider(identifier) {
            override fun create(): TextureResources {
                ensureAllocated()
                val color = texture ?: ErrorManager.skyHanniError("Atlas $identifier has no color texture")
                val view = textureView ?: ErrorManager.skyHanniError("Atlas $identifier has no color texture view")
                return TextureResources(color, view, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST))
            }

            override fun release(handle: TextureResources) = Unit
        }
    }
    //? }

    init {
        DelayedRun.runNextTick {
            ChatUtils.debug("Registering SkyHanniAbstractAtlas $identifier")
            //~ if < 26.4 'provider.register()' -> 'Minecraft.getInstance().textureManager.register(identifier, this)'
            provider.register()
        }
    }

    protected var sizePixels = 0
        private set
    protected val entries = HashMap<K, E>()
    private var packer: SkyHanniAtlasBinPacker? = null

    protected abstract val colorLabel: String
    protected abstract val depthLabel: String

    private val textureUsage = GpuTexture.USAGE_RENDER_ATTACHMENT or
        GpuTexture.USAGE_TEXTURE_BINDING or
        GpuTexture.USAGE_COPY_SRC or
        GpuTexture.USAGE_COPY_DST

    protected fun ensureAllocated() {
        if (texture != null) return
        val size = 512.coerceAtMost(RenderSystem.getDevice().deviceInfo.limits().maxTextureSizeForFormat(GpuFormat.RGBA8_UNORM))
        sizePixels = size
        allocateTextures(size, colorLabel, depthLabel, textureUsage)
        packer = SkyHanniAtlasBinPacker(size)
        onAllocated()
    }

    /** Called immediately after the atlas GPU resources are first allocated. */
    protected open fun onAllocated() {}

    /** Attempts to insert a square slot of [size] pixels. Returns null if the atlas is full. */
    internal fun tryInsert(size: Int): SkyHanniAtlasBinPacker.PackedNode? = packer?.insert(size)

    /** Computes (u, v) atlas coordinates for a slot at ([slotX], [slotY]). */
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
        close()
        //? if >= 26.4
        provider.register()
    }

    override fun close() {
        super.close()
        packer = null
    }

    //? if < 26.4 {
    /*override fun dumpContents(id: Identifier, path: Path) {
        ChatUtils.debug("dumping $id to $path")
        val texture = this.texture ?: return ChatUtils.debug("no texture")
        try {
            TextureUtil.writeAsPNG(path, id.toDebugFileName(), texture, 0) { i -> i }
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e,
                "Failed to dump atlas texture",
                "id" to id.toString(),
                "path" to path.toString(),
            )
        }
    }*/
    //? }
}
