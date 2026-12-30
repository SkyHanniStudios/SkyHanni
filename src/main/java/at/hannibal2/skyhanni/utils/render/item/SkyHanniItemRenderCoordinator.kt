package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.VectorUtils.isEqualTo
import com.mojang.renderpearl.api.textures.GpuTextureView
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.render.GuiItemAtlas
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.resources.Identifier
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

//? if >= 26.4 {
import at.hannibal2.skyhanni.utils.render.texture.TextureUtils
import net.minecraft.client.renderer.texture.ExternalTextureProvider
import net.minecraft.client.renderer.texture.TextureResources
//? } else {
/*import at.hannibal2.skyhanni.test.command.ErrorManager
import com.mojang.blaze3d.platform.TextureUtil
import net.minecraft.client.renderer.texture.AbstractTexture
import net.minecraft.client.renderer.texture.Dumpable
import java.nio.file.Path*/
//? }

@SkyHanniModule
internal object SkyHanniItemRenderCoordinator {
    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Item Atlas")
        event.addIrrelevant {
            add("Atlases: ${state.atlasesBySlotSize.size}")
            state.atlasesBySlotSize.values.forEach { sized ->
                add("identifier: ${sized.identifier}, sizePixels: ${sized.atlas.textureSize()}, last used frame: ${sized.lastUsedFrame}")
            }
            add("Settle tracker entries: ${state.settleTracker.size}")
        }
    }

    private const val SETTLE_FRAMES = 4
    private const val IDLE_EVICT_FRAMES = 100
    private const val SCALE_EPSILON = 0.01f

    //? if < 26.4 {
    /*private class AtlasDump(view: GpuTextureView) : AbstractTexture(), Dumpable {
        init {
            texture = view.texture()
            textureView = view
        }

        override fun close() = Unit

        override fun dumpContents(id: Identifier, path: Path) {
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
        }
    }*/
    //? }

    private class SizedAtlas(val atlas: GuiItemAtlas, slotSize: Int, var lastUsedFrame: Int) : AutoCloseable {
        val identifier: Identifier = SkyHanniMod.id("item_atlas_$slotSize")
        private var dumpRegistered = false

        fun registerDump(view: GpuTextureView) {
            if (dumpRegistered) return
            dumpRegistered = true
            ChatUtils.debug("Registering item atlas $identifier")
            val textureManager = Minecraft.getInstance().textureManager
            //? if >= 26.4 {
            val resources = TextureResources(view.texture(), view, TextureUtils.repeatSampler())
            textureManager.registerProvider(identifier, ExternalTextureProvider(resources))
            //? } else {
            /*textureManager.register(identifier, AtlasDump(view))*/
            //? }
        }

        override fun close() {
            if (dumpRegistered) Minecraft.getInstance().textureManager.release(identifier)
            atlas.close()
        }
    }

    private data class SettleEntry(
        var rotationVec: Vec3,
        var lastScale: Float,
        var framesStable: Int,
        var lastSeenFrame: Int,
    )

    private class CoordinatorState : Resettable {
        val atlasesBySlotSize = HashMap<Int, SizedAtlas>()
        val settleTracker = HashMap<Int, SettleEntry>()
        var frameNumber = 0
        var preparedThisFrame = false
    }

    private val state = CoordinatorState()

    fun closeAtlases() {
        state.atlasesBySlotSize.values.forEach { it.close() }
        state.reset()
    }

    fun prepare(
        itemState: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        featureRenderDispatcher: FeatureRenderDispatcher,
        guiScale: Int,
    ) {
        if (!state.preparedThisFrame) {
            state.preparedThisFrame = true
            prepareAtlases(guiRenderState, featureRenderDispatcher, guiScale)
        }
        if (!isSettled(itemState)) itemState.itemStackRenderState.setAnimated()
        val sized = state.atlasesBySlotSize[itemState.pixelSize(guiScale)] ?: return
        val slot = sized.atlas.getOrUpdate(itemState.itemStackRenderState) ?: return
        sized.registerDump(slot.textureView())
        itemState.submitBlit(guiRenderState, slot)
    }

    @JvmStatic
    fun endFrame() {
        val frameNumber = state.frameNumber
        if (frameNumber % IDLE_EVICT_FRAMES == 0) {
            state.settleTracker.values.removeIf { frameNumber - it.lastSeenFrame > IDLE_EVICT_FRAMES }
        }
        state.atlasesBySlotSize.values.removeIf { sized ->
            sized.atlas.endFrame()
            (frameNumber - sized.lastUsedFrame > IDLE_EVICT_FRAMES).also { idle -> if (idle) sized.close() }
        }
        state.preparedThisFrame = false
        state.frameNumber++
    }

    private fun isSettled(itemState: SkyHanniGuiItemRenderState): Boolean {
        val frameNumber = state.frameNumber
        val settle = state.settleTracker.getOrPut(itemState.stableId) {
            SettleEntry(itemState.rotationVector, itemState.adjustedScale, 0, frameNumber)
        }
        settle.lastSeenFrame = frameNumber
        val stable = settle.rotationVec.isEqualTo(itemState.rotationVector) &&
            abs(settle.lastScale - itemState.adjustedScale) < SCALE_EPSILON
        if (stable) {
            settle.framesStable++
        } else {
            settle.rotationVec = itemState.rotationVector
            settle.lastScale = itemState.adjustedScale
            settle.framesStable = 0
        }
        return settle.framesStable >= SETTLE_FRAMES || (stable && !itemState.isAnimated())
    }

    private fun prepareAtlases(
        guiRenderState: GuiRenderState,
        featureRenderDispatcher: FeatureRenderDispatcher,
        guiScale: Int,
    ) {
        val itemsBySlotSize = HashMap<Int, MutableSet<Any>>()
        guiRenderState.forEachPictureInPicture { pip ->
            if (pip !is SkyHanniGuiItemRenderState) return@forEachPictureInPicture
            itemsBySlotSize.getOrPut(pip.pixelSize(guiScale)) { HashSet() }.add(pip.itemStackRenderState.modelIdentity)
        }
        itemsBySlotSize.forEach { slotSize, items ->
            val existing = state.atlasesBySlotSize[slotSize]
            if (existing != null) {
                existing.lastUsedFrame = state.frameNumber
                if (existing.atlas.tryPrepareFor(items)) return@forEach
            }
            val textureSize = GuiItemAtlas.computeTextureSizeFor(slotSize, items.size)
            if (existing?.atlas?.textureSize() == textureSize) return@forEach
            existing?.close()
            val atlas = GuiItemAtlas(featureRenderDispatcher, textureSize, slotSize)
            state.atlasesBySlotSize[slotSize] = SizedAtlas(atlas, slotSize, state.frameNumber)
        }
    }
}
