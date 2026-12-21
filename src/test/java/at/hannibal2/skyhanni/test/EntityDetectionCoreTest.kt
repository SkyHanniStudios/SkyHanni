package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.entity.EntityDetectionCore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EntityDetectionCoreTest {

    private data class Fake(val id: Int)

    private class Detector : EntityDetectionCore<Fake, Unit>(TRY_LIMIT) {
        val findable = mutableSetOf<Int>()
        val far = mutableSetOf<Int>()
        val spawned = mutableListOf<Int>()
        val despawned = mutableListOf<Int>()
        val missed = mutableListOf<Int>()
        val refreshed = mutableListOf<Fake>()

        override val enabled = true
        override val detectedCount get() = spawned.size
        override val Fake.entityId get() = id
        override fun Fake.isTracked() = true
        override fun clear() = reset()
        override fun Fake.categorize() = Unit
        override fun Fake.despawn() = (id in spawned).also { if (it) despawned += id }
        override fun Retry<Fake, Unit>.trySpawn() = (entity.id in findable).also { if (it) spawned += entity.id }
        override fun Retry<Fake, Unit>.outsideRange() = entity.id in far

        override fun Fake.refreshed() {
            refreshed += this
        }

        override fun Retry<Fake, Unit>.missed() {
            missed += entity.id
        }
    }

    private val core = Detector()

    private fun tick(vararg ids: Int) {
        core.handleRetries()
        core.update(ids.map(::Fake).asSequence())
    }

    @Test
    fun retriesUntilSpawned() {
        repeat(4) { tick(1) }
        assertEquals(3, core.retries[1]?.times)
        core.findable += 1
        tick(1)
        assertEquals(listOf(1), core.spawned)
        assertTrue(core.retries.isEmpty())
    }

    @Test
    fun outOfRangeKeepsTries() {
        core.far += 1
        repeat(5) { tick(1) }
        assertEquals(0, core.retries[1]?.times)
    }

    @Test
    fun missedOnceAtLimit() {
        repeat(TRY_LIMIT + 5) { tick(1) }
        assertEquals(listOf(1), core.missed)
        assertEquals(setOf(1), core.retries.keys)
    }

    @Test
    fun goneEntityIsDespawnedOrDequeued() {
        core.findable += 1
        tick(1, 2)
        tick(1, 2)
        tick()
        assertEquals(listOf(1), core.despawned)
        assertTrue(core.retries.isEmpty())
    }

    @Test
    fun retriesToDropSkipsNextInIdOrder() {
        core.findable += listOf(1, 2)
        tick(2, 1)
        core.retriesToDrop = 1
        tick(2, 1)
        assertEquals(listOf(2), core.spawned)
        assertEquals(0, core.retriesToDrop)
    }

    @Test
    fun repeatedSpawnPacketRefreshesReference() {
        val fresh = Fake(1)
        tick(1)
        core.onSpawnPacket(1)
        repeat(2) { core.refreshReferences { fresh } }
        assertTrue(core.refreshed.isEmpty())
        core.onSpawnPacket(1)
        repeat(2) { core.refreshReferences { fresh } }
        assertSame(fresh, core.retries[1]?.entity)
        assertSame(fresh, core.current.single())
        assertEquals(listOf(fresh), core.refreshed)
    }

    @Test
    fun resetClearsState() {
        tick(1)
        core.retriesToDrop = 2
        core.reset()
        assertTrue(core.retries.isEmpty())
        assertTrue(core.current.isEmpty())
        assertEquals(0, core.retriesToDrop)
    }

    companion object {
        private const val TRY_LIMIT = 10
    }
}
