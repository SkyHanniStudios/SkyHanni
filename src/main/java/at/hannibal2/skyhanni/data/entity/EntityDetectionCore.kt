package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainTo
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.refreshReference
import java.util.SortedMap
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.reflect.KClass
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
    private val type: KClass<E>,
    private val maxRetries: Int,
    private val state: DefaultEntityDetectionState<E, C>,
) : EntityDetectionState<E, C> by state {

    constructor(
        type: KClass<E>,
        maxRetries: Int = MAX_RETRIES,
    ) : this(type, maxRetries, DefaultEntityDetectionState())

    class Retry<E : Any, C : Any>(var entity: E, val category: C) {
        var times = 0
    }

    private val seenPacketIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val refreshPackets = ConcurrentLinkedQueue<Int>()

    protected abstract val E.entityId: Int
    protected abstract fun E.categorize(): C?
    protected abstract fun E.despawn(): Boolean
    protected abstract fun E.refreshed(): Unit?
    protected abstract fun Retry<E, C>.trySpawn(): Boolean
    protected open fun Retry<E, C>.outsideRange(): Boolean = false
    protected open fun Retry<E, C>.missed() = Unit

    fun addRetry(entity: E) {
        val category = entity.categorize() ?: return
        retries[entity.entityId] = Retry(entity, category)
    }

    fun removeRetry(entity: E) {
        retries -= entity.entityId
    }

    fun getRetry(entity: E): Retry<E, C>? = retries[entity.entityId]

    @OptIn(AllEntitiesGetter::class)
    fun update(filter: (E) -> Boolean) = update(EntityUtils.getAllEntities().filterIsInstance(type.java).filter(filter))

    fun update(entities: Sequence<E>) {
        val previous = current.toSet()
        state.current.clear()
        state.current += entities
        (current - previous).forEach(::addRetry)
        (previous - current).forEach { it.handleGone() }
    }

    fun handleRetries() = retries.values.removeIf { it.isResolved() }

    fun onSpawnPacket(id: Int) {
        if (!seenPacketIds.add(id)) refreshPackets += id
    }

    fun forgetPackets() = seenPacketIds.clear()

    fun refreshReferences(lookup: (Int) -> E? = { type.safeCast(EntityUtils.getEntityByID(it)) }) {
        state.pendingRefreshes.removeIf { id -> lookup(id)?.also { it.refresh() } != null }
        refreshPackets.drainTo(state.pendingRefreshes)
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

    companion object {
        const val MAX_RETRIES = 20 * 5
    }
}
