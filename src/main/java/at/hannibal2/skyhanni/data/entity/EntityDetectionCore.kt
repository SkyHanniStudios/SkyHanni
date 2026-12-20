package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.config.storage.Resettable
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainTo
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.refreshReference
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * What a detection reset clears. [retriesToDrop] queued retries are removed on the next pass without a spawn try.
 */
interface EntityDetectionState<E : Any, C : Any> : Resettable {
    val retries: MutableMap<Int, EntityDetectionCore.Retry<E, C>>
    val current: MutableSet<E>
    val previous: MutableSet<E>
    val pendingUpdates: MutableSet<Int>
    var retriesToDrop: Int
}

private class DefaultEntityDetectionState<E : Any, C : Any> : EntityDetectionState<E, C> {
    override val retries = TreeMap<Int, EntityDetectionCore.Retry<E, C>>()
    override val current = mutableSetOf<E>()
    override val previous = mutableSetOf<E>()
    override val pendingUpdates = mutableSetOf<Int>()
    override var retriesToDrop = 0
}

/**
 * The base of mob detection and entity group detection: per-tick entity diff, retry queue, reference refresh.
 * [trySpawn] returns false to try again later, [despawn] returns false for an undetected entity.
 */
abstract class EntityDetectionCore<E : Any, C : Any>(
    private val maxRetries: Int,
) : EntityDetectionState<E, C> by DefaultEntityDetectionState<E, C>() {

    class Retry<E : Any, C : Any>(var entity: E, val category: C, var times: Int = 0)

    private val seenPacketIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()
    private val updatePackets = ConcurrentLinkedQueue<Int>()

    protected abstract val E.entityId: Int
    protected abstract fun E.categorize(): C?
    protected abstract fun E.despawn(): Boolean
    protected abstract fun E.refreshed(): Unit?
    protected abstract fun Retry<E, C>.outsideRange(): Boolean
    protected abstract fun Retry<E, C>.trySpawn(): Boolean
    protected abstract fun Retry<E, C>.missed()

    fun addRetry(entity: E) {
        val category = entity.categorize() ?: return
        retries[entity.entityId] = Retry(entity, category)
    }

    fun removeRetry(entity: E) {
        retries -= entity.entityId
    }

    fun getRetry(entity: E): Retry<E, C>? = retries[entity.entityId]

    fun update(entities: Sequence<E>) {
        previous.clear()
        previous += current
        current.clear()
        current += entities
        (current - previous).forEach(::addRetry)
        (previous - current).forEach { it.handleGone() }
    }

    fun handleRetries() = retries.values.removeIf { it.isResolved() }

    fun onSpawnPacket(id: Int) {
        if (!seenPacketIds.add(id)) updatePackets += id
    }

    fun forgetPackets() = seenPacketIds.clear()

    fun refreshReferences(lookup: (Int) -> E?) {
        pendingUpdates.removeIf { id -> lookup(id)?.also { it.refresh() } != null }
        updatePackets.drainTo(pendingUpdates)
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
        current.refreshReference(this)
        previous.refreshReference(this)
        refreshed()
    }

    private fun E.handleGone() {
        if (!despawn()) removeRetry(this)
        seenPacketIds -= entityId
    }
}
