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

    private class FakeHandler : EntityDetectionCore.Handler<Fake, String> {
        val findable = mutableSetOf<Int>()
        val far = mutableSetOf<Int>()
        val spawned = mutableListOf<Int>()
        val despawned = mutableListOf<Int>()
        val missed = mutableListOf<Int>()
        val refreshed = mutableListOf<Fake>()

        override fun idOf(entity: Fake): Int = entity.id
        override fun categorize(entity: Fake): String? = if (entity.tracked) CATEGORY else null
        override fun outsideRange(entity: Fake, category: String): Boolean = entity.id in far

        override fun trySpawn(entity: Fake, category: String): Boolean {
            if (entity.id !in findable) return false
            spawned += entity.id
            return true
        }

        override fun despawn(entity: Fake): Boolean {
            if (entity.id !in spawned) return false
            despawned += entity.id
            return true
        }

        override fun missed(retry: EntityDetectionCore.Retry<Fake, String>) {
            missed += retry.entity.id
        }

        override fun refreshed(entity: Fake) {
            refreshed += entity
        }
    }

    private val handler = FakeHandler()
    private val core = EntityDetectionCore(handler, MAX_RETRIES)

    private fun tick(vararg entities: Fake) {
        core.handleRetries()
        core.update(entities.asSequence())
    }

    @Test
    fun `a new entity is queued and spawned on the next tick`() {
        handler.findable += 1
        tick(Fake(1))
        assertEquals(setOf(1), core.retries.keys)
        tick(Fake(1))
        assertEquals(listOf(1), handler.spawned)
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
        assertTrue(handler.spawned.isEmpty())
        handler.findable += 1
        tick(Fake(1))
        assertEquals(listOf(1), handler.spawned)
    }

    @Test
    fun `an entity out of range waits without using up tries`() {
        handler.findable += 1
        handler.far += 1
        tick(Fake(1))
        repeat(5) { tick(Fake(1)) }
        assertEquals(0, core.retries[1]?.times)
        handler.far -= 1
        tick(Fake(1))
        assertEquals(listOf(1), handler.spawned)
    }

    @Test
    fun `the try limit reports the entity once and keeps it queued`() {
        tick(Fake(1))
        repeat(MAX_RETRIES + 3) { tick(Fake(1)) }
        assertEquals(listOf(1), handler.missed)
        assertEquals(setOf(1), core.retries.keys)
    }

    @Test
    fun `a spawned entity that is gone is despawned`() {
        handler.findable += 1
        tick(Fake(1))
        tick(Fake(1))
        tick()
        assertEquals(listOf(1), handler.despawned)
    }

    @Test
    fun `a queued entity that is gone leaves the queue`() {
        tick(Fake(1))
        tick()
        assertTrue(core.retries.isEmpty())
        assertTrue(handler.despawned.isEmpty())
    }

    @Test
    fun `an extern remove drops the next queued entity without a spawn try`() {
        handler.findable += listOf(1, 2)
        tick(Fake(1), Fake(2))
        core.externRemoveOfRetryAmount = 1
        tick(Fake(1), Fake(2))
        assertEquals(listOf(2), handler.spawned)
        assertEquals(0, core.externRemoveOfRetryAmount)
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
        assertEquals(1, handler.refreshed.size)
    }

    @Test
    fun `a first spawn packet refreshes nothing`() {
        tick(Fake(1))
        core.onSpawnPacket(1)
        core.refreshReferences { Fake(1) }
        core.refreshReferences { Fake(1) }
        assertTrue(handler.refreshed.isEmpty())
    }

    @Test
    fun `clear drops the queue and both entity sets`() {
        tick(Fake(1))
        tick(Fake(1))
        core.clear()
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
