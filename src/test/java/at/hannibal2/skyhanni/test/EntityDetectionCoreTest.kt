package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.data.entity.EntityDetectionCore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EntityDetectionCoreTest {

    private class Fake(val id: Int, val tracked: Boolean = true) {
        override fun equals(other: Any?): Boolean = other is Fake && other.id == id
        override fun hashCode(): Int = id
    }

    private class FakeDetector : EntityDetectionCore<Fake, String>(MAX_RETRIES) {
        val findable = mutableSetOf<Int>()
        val far = mutableSetOf<Int>()
        val spawned = mutableListOf<Int>()
        val despawned = mutableListOf<Int>()
        val missed = mutableListOf<Int>()
        val refreshed = mutableListOf<Fake>()

        override val Fake.entityId: Int get() = id
        override fun Fake.categorize(): String? = if (tracked) CATEGORY else null
        override fun Retry<Fake, String>.outsideRange(): Boolean = entity.id in far

        override fun Fake.despawn(): Boolean {
            if (id !in spawned) return false
            despawned += id
            return true
        }

        override fun Fake.refreshed() {
            refreshed += this
        }

        override fun Retry<Fake, String>.trySpawn(): Boolean {
            val id = entity.id
            if (id !in findable) return false
            spawned += id
            return true
        }

        override fun Retry<Fake, String>.missed() {
            missed += entity.id
        }
    }

    private val core = FakeDetector()

    private fun tick(vararg entities: Fake) {
        core.handleRetries()
        core.update(entities.asSequence())
    }

    @Test
    fun `a new entity is queued and spawned on the next tick`() {
        core.findable += 1
        tick(Fake(1))
        assertEquals(setOf(1), core.retries.keys)
        tick(Fake(1))
        assertEquals(listOf(1), core.spawned)
        assertTrue(core.retries.isEmpty())
    }

    @Test
    fun `an entity with no category is never queued`() {
        tick(Fake(1, tracked = false))
        assertTrue(core.retries.isEmpty())
    }

    @Test
    fun `an entity is retried until it is found`() {
        tick(Fake(1))
        repeat(3) { tick(Fake(1)) }
        assertEquals(3, core.retries[1]?.times)
        assertTrue(core.spawned.isEmpty())
        core.findable += 1
        tick(Fake(1))
        assertEquals(listOf(1), core.spawned)
    }

    @Test
    fun `an entity out of range waits without using up tries`() {
        core.findable += 1
        core.far += 1
        tick(Fake(1))
        repeat(5) { tick(Fake(1)) }
        assertEquals(0, core.retries[1]?.times)
        core.far -= 1
        tick(Fake(1))
        assertEquals(listOf(1), core.spawned)
    }

    @Test
    fun `the try limit reports the entity once and keeps it queued`() {
        tick(Fake(1))
        repeat(MAX_RETRIES + 3) { tick(Fake(1)) }
        assertEquals(listOf(1), core.missed)
        assertEquals(setOf(1), core.retries.keys)
    }

    @Test
    fun `a spawned entity that is gone is despawned`() {
        core.findable += 1
        tick(Fake(1))
        tick(Fake(1))
        tick()
        assertEquals(listOf(1), core.despawned)
    }

    @Test
    fun `a queued entity that is gone leaves the queue`() {
        tick(Fake(1))
        tick()
        assertTrue(core.retries.isEmpty())
        assertTrue(core.despawned.isEmpty())
    }

    @Test
    fun `an extern remove drops the next queued entity without a spawn try`() {
        core.findable += listOf(1, 2)
        tick(Fake(1), Fake(2))
        core.retriesToDrop = 1
        tick(Fake(1), Fake(2))
        assertEquals(listOf(2), core.spawned)
        assertEquals(0, core.retriesToDrop)
    }

    @Test
    fun `a repeated spawn packet refreshes the entity reference`() {
        val old = Fake(1)
        val new = Fake(1)
        tick(old)
        core.onSpawnPacket(1)
        core.onSpawnPacket(1)
        core.refreshReferences { null }
        core.refreshReferences { new }
        assertSame(new, core.retries[1]?.entity)
        assertSame(new, core.current.single())
        assertEquals(1, core.refreshed.size)
    }

    @Test
    fun `a first spawn packet refreshes nothing`() {
        tick(Fake(1))
        core.onSpawnPacket(1)
        core.refreshReferences { Fake(1) }
        core.refreshReferences { Fake(1) }
        assertTrue(core.refreshed.isEmpty())
    }

    @Test
    fun `a reset drops the queue and both entity sets`() {
        tick(Fake(1))
        tick(Fake(1))
        core.reset()
        assertTrue(core.retries.isEmpty())
        assertTrue(core.current.isEmpty())
        assertTrue(core.previous.isEmpty())
        assertNull(core.getRetry(Fake(1)))
    }

    companion object {
        private const val MAX_RETRIES = 10
        private const val CATEGORY = "any"
    }
}
