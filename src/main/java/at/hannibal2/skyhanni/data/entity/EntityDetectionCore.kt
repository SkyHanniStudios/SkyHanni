package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainTo
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * The backend shared by mob detection and entity group detection: per-tick entity diff, retry queue, reference refresh.
 */
class EntityDetectionCore<E : Any, C : Any>(private val handler: Handler<E, C>, private val maxRetries: Int) {

    /**
     * What a detector supplies. [trySpawn] returns false to try again later, [despawn] returns false for an undetected entity.
     */
    interface Handler<E : Any, C : Any> {
        fun idOf(entity: E): Int
        fun categorize(entity: E): C?
        fun outsideRange(entity: E, category: C): Boolean
        fun trySpawn(entity: E, category: C): Boolean
        fun despawn(entity: E): Boolean
        fun missed(retry: Retry<E, C>)
        fun refreshed(entity: E)
    }

    class Retry<E : Any, C : Any>(var entity: E, var times: Int, val category: C)

    val retries = TreeMap<Int, Retry<E, C>>()
    val current = mutableSetOf<E>()
    val previous = mutableSetOf<E>()
    var externRemoveOfRetryAmount = 0

    private val seenPacketIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val updatePackets = ConcurrentLinkedQueue<Int>()
    private val pendingUpdates = mutableSetOf<Int>()

    fun addRetry(entity: E) {
        val category = handler.categorize(entity) ?: return
        retries[handler.idOf(entity)] = Retry(entity, 0, category)
    }

    fun removeRetry(entity: E) {
        retries.remove(handler.idOf(entity))
    }

    fun getRetry(entity: E): Retry<E, C>? = retries[handler.idOf(entity)]

    fun update(entities: Sequence<E>) {
        previous.clear()
        previous.addAll(current)
        current.clear()
        current.addAll(entities)
        (current - previous).forEach { addRetry(it) }
        (previous - current).forEach { despawn(it) }
    }

    fun handleRetries() {
        val iterator = retries.iterator()
        while (iterator.hasNext()) {
            val retry = iterator.next().value
            if (externRemoveOfRetryAmount > 0) {
                iterator.remove()
                externRemoveOfRetryAmount--
                continue
            }
            if (handler.outsideRange(retry.entity, retry.category)) continue
            if (retry.times == maxRetries) handler.missed(retry)
            if (!handler.trySpawn(retry.entity, retry.category)) {
                retry.times++
                continue
            }
            iterator.remove()
        }
    }

    fun onSpawnPacket(id: Int) {
        if (!seenPacketIds.add(id)) updatePackets.add(id)
    }

    fun forgetPackets() {
        seenPacketIds.clear()
    }

    fun clear() {
        retries.clear()
        current.clear()
        previous.clear()
        pendingUpdates.clear()
        externRemoveOfRetryAmount = 0
    }

    fun refreshReferences(lookup: (Int) -> E?) {
        val iterator = pendingUpdates.iterator()
        while (iterator.hasNext()) {
            val entity = lookup(iterator.next()) ?: continue
            getRetry(entity)?.entity = entity
            current.refresh(entity)
            previous.refresh(entity)
            handler.refreshed(entity)
            iterator.remove()
        }
        updatePackets.drainTo(pendingUpdates)
    }

    private fun despawn(entity: E) {
        if (!handler.despawn(entity)) removeRetry(entity)
        seenPacketIds.remove(handler.idOf(entity))
    }

    private fun MutableSet<E>.refresh(entity: E) {
        if (remove(entity)) add(entity)
    }
}
