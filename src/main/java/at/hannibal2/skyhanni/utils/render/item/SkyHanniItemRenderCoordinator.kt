package at.hannibal2.skyhanni.utils.render.item

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.VectorUtils.isEqualTo
import at.hannibal2.skyhanni.utils.render.item.atlas.SkyHanniItemAtlas
import net.minecraft.client.renderer.ProjectionMatrixBuffer
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

@SkyHanniModule
internal object SkyHanniItemRenderCoordinator {
    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Item Atlas")
        event.addIrrelevant {
            atlas.atlasDebugInfo().forEach(::add)
            add("Realtime slot pools: ${state.slotPools.size} sizes, ${state.slotPools.values.sumOf { it.slots.size }} slots")
            add("Settle tracker entries: ${state.settleTracker.size}")
        }
    }

    // Items actively spinning re-render every frame, same as Mojang's isAnimated path.
    // Items that have been stable for this many frames are committed to the atlas.
    private const val SETTLE_FRAMES = 4
    private const val IDLE_EVICT_FRAMES = 100
    private const val SCALE_EPSILON = 0.01f

    private val submitNodeStorage = SubmitNodeStorage()
    private val projectionBuffer by lazy { ProjectionMatrixBuffer("SkyHanni items") }
    private val atlas by lazy { SkyHanniItemAtlas() }

    private class RealtimeSlotPool {
        val slots = ArrayList<SkyHanniRealtimeItemSlot>()
        var cursor = 0
    }

    private class CoordinatorState : Resettable {
        // Slot size -> Pool
        val slotPools = HashMap<Int, RealtimeSlotPool>()
        // Keyed by stableId, NOT by atlasKey
        val settleTracker = HashMap<Int, SettleEntry>()
        var frameNumber = 0
        var preparedThisFrame = false
    }

    private val state = CoordinatorState()

    fun invalidateAtlas() {
        atlas.invalidate()
        resetState()
    }

    fun closeAtlas() {
        atlas.close()
        projectionBuffer.close()
        resetState()
    }

    fun prepare(
        itemState: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        featureRenderDispatcher: FeatureRenderDispatcher,
        guiScale: Int,
    ) {
        if (!state.preparedThisFrame) {
            state.preparedThisFrame = true
            state.slotPools.values.forEach { it.cursor = 0 }
        }
        val context = SkyHanniItemRenderContext(
            submitNodeStorage, featureRenderDispatcher, projectionBuffer, state.frameNumber, guiScale,
        )
        if (isSettled(itemState)) {
            val hit = with(atlas) { context.renderAndBlit(itemState, guiRenderState) }
            if (hit) return
        }
        acquireRealtimeSlot(context.pixelSizeOf(itemState)).render(context, itemState, guiRenderState)
    }

    @JvmStatic
    fun endFrame() {
        val frameNumber = state.frameNumber
        if (frameNumber % IDLE_EVICT_FRAMES == 0) {
            state.settleTracker.values.removeIf { frameNumber - it.lastSeenFrame > IDLE_EVICT_FRAMES }
        }
        state.slotPools.values.removeIf { pool ->
            // Slots are acquired front-to-back, so the stalest slot is always last
            while (pool.slots.isNotEmpty() && frameNumber - pool.slots.last().lastUsedFrame > IDLE_EVICT_FRAMES) {
                pool.slots.removeLast().close()
            }
            pool.slots.isEmpty()
        }
        atlas.pruneFrames(frameNumber)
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

    private fun acquireRealtimeSlot(slotSize: Int): SkyHanniRealtimeItemSlot {
        val pool = state.slotPools.getOrPut(slotSize) { RealtimeSlotPool() }
        val slot = pool.slots.getOrNull(pool.cursor) ?: SkyHanniRealtimeItemSlot(slotSize).also(pool.slots::add)
        pool.cursor++
        slot.lastUsedFrame = state.frameNumber
        return slot
    }

    private fun resetState() {
        state.slotPools.values.forEach { pool -> pool.slots.forEach { it.close() } }
        state.reset()
    }

    private data class SettleEntry(
        var rotationVec: Vec3,
        var lastScale: Float,
        var framesStable: Int,
        var lastSeenFrame: Int,
    )
}
