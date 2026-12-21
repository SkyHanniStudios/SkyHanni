package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.ReflectionUtils.findGenericSuperclassTypeArgument
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.splitCamelCase
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainTo
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.refreshReference
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundLoginPacket
import net.minecraft.world.entity.Entity
import java.util.SortedMap
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.reflect.full.safeCast

/**
 * What a detector shows of its state. The next [retriesToDrop] retries in id order are removed without a spawn try.
 */
interface EntityDetectionState<E : Any, C : Any> : Resettable {
    val retries: SortedMap<Int, EntityDetectionCore.Retry<E, C>>
    val current: Set<E>
    var retriesToDrop: Int
}

private class DefaultEntityDetectionState<E : Any, C : Any> : EntityDetectionState<E, C> {
    override val retries = TreeMap<Int, EntityDetectionCore.Retry<E, C>>()
    override val current = mutableSetOf<E>()
    override var retriesToDrop = 0
    val pendingRefreshes = mutableSetOf<Int>()
}

/**
 * The base of mob detection and entity group detection: per-tick entity diff, retry queue, reference refresh.
 * [trySpawn] returns false to try again later, [despawn] returns false for an undetected entity.
 */
abstract class EntityDetectionCore<E : Any, C : Any> private constructor(
    private val maxRetries: Int,
    private val state: DefaultEntityDetectionState<E, C>,
) : EntityDetectionState<E, C> by state {

    constructor(maxRetries: Int = MAX_RETRIES) : this(maxRetries, DefaultEntityDetectionState())

    class Retry<E : Any, C : Any>(var entity: E, val category: C) {
        var times = 0
    }

    private val type by lazy { findGenericSuperclassTypeArgument<EntityDetectionCore<*, *>, E>().kotlin }
    private val name by lazy { javaClass.simpleName.splitCamelCase() }
    private val seenPacketIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val refreshPackets = ConcurrentLinkedQueue<Int>()
    private val shouldClear = AtomicBoolean(false)

    @Volatile
    protected var active = false
        private set

    init {
        cores += this
    }

    protected abstract val enabled: Boolean
    protected abstract val detectedCount: Int
    protected abstract fun E.isTracked(): Boolean
    protected abstract fun E.categorize(): C?
    protected abstract fun E.despawn(): Boolean
    protected abstract fun E.refreshed(): Unit?
    protected abstract fun Retry<E, C>.trySpawn(): Boolean
    protected abstract fun clear()
    protected open val acceptsPackets: Boolean get() = true
    protected open val E.entityId: Int get() = (this as Entity).id
    protected open fun Retry<E, C>.outsideRange(): Boolean = false
    protected open fun Retry<E, C>.missed() = Unit
    protected open fun beforeRetries() = Unit
    protected open fun afterUpdate() = Unit

    fun addRetry(entity: E) {
        val category = entity.categorize() ?: return
        retries[entity.entityId] = Retry(entity, category)
    }

    fun removeRetry(entity: E) {
        retries -= entity.entityId
    }

    fun getRetry(entity: E): Retry<E, C>? = retries[entity.entityId]

    fun update(entities: Sequence<E>) = current.toSet().let { previous ->
        state.current.clear()
        state.current += entities
        (current - previous).forEach(::addRetry)
        (previous - current).forEach { it.handleGone() }
    }

    fun handleRetries() = retries.values.removeIf { it.isResolved() }

    fun onSpawnPacket(id: Int) {
        if (!seenPacketIds.add(id)) refreshPackets += id
    }

    fun refreshReferences(lookup: (Int) -> E? = { type.safeCast(EntityUtils.getEntityByID(it)) }) {
        state.pendingRefreshes.removeIf { id -> lookup(id)?.also { it.refresh() } != null }
        refreshPackets.drainTo(state.pendingRefreshes)
    }

    @OptIn(AllEntitiesGetter::class)
    private fun worldEntities() = EntityUtils.getAllEntities().filterIsInstance(type.java).filter { it.isTracked() }

    private fun tick() {
        if (shouldClear.getAndSet(false)) clear()
        if (!SkyBlockUtils.inSkyBlock) return
        active = enabled
        refreshReferences()
        beforeRetries()
        handleRetries()
        update(if (active) worldEntities() else emptySequence())
        afterUpdate()
        if (!active) clear()
    }

    private fun onLogin() {
        shouldClear.set(true)
        seenPacketIds.clear()
    }

    private fun collectDebug(event: DebugDataCollectEvent) {
        event.title(name)
        if (!enabled) {
            event.addData("$name is disabled!")
        } else {
            event.addIrrelevant {
                val outside = retries.values.count { it.outsideRange() }
                add("normal enabled")
                add("Active: $detectedCount")
                add("Searching: ${retries.size - outside}")
                add("Over Max Search Count: ${retries.values.count { it.times > maxRetries }}")
                add("Outside of Range: $outside")
            }
        }
    }

    private fun Retry<E, C>.isResolved(): Boolean {
        if (retriesToDrop > 0) {
            retriesToDrop--
            return true
        }
        if (outsideRange()) return false
        if (times == maxRetries) missed()
        return trySpawn().also { spawned -> if (!spawned) times++ }
    }

    private fun E.refresh() {
        getRetry(this)?.entity = this
        state.current.refreshReference(this)
        refreshed()
    }

    private fun E.handleGone() {
        if (!despawn()) removeRetry(this)
        seenPacketIds -= entityId
    }

    @SkyHanniModule
    companion object {
        const val MAX_RETRIES = 20 * 5

        private val cores = CopyOnWriteArrayList<EntityDetectionCore<*, *>>()

        @HandleEvent
        private fun onTick() = cores.forEach { it.tick() }

        @HandleEvent
        private fun onWorldChange() = cores.forEach { it.shouldClear.set(true) }

        @HandleEvent
        private fun onDisconnect() = cores.forEach { it.shouldClear.set(true) }

        @HandleEvent
        private fun onDebugDataCollect(event: DebugDataCollectEvent) = cores.forEach { it.collectDebug(event) }

        @HandleEvent
        private fun onPacketReceived(event: PacketReceivedEvent) {
            when (val packet = event.packet) {
                is ClientboundAddEntityPacket -> cores.filter { it.acceptsPackets }.forEach { it.onSpawnPacket(packet.id) }
                is ClientboundLoginPacket -> cores.forEach { it.onLogin() }
            }
        }
    }
}
