package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.test.command.record.RecordParticlesCommand
import at.hannibal2.skyhanni.utils.LorenzVec
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Groups the particle packets seen at one subject by shape, and works out how many arrive per burst and how often.
 */
class ParticleTally {

    private val ticksByShape = ConcurrentHashMap<RecordedParticle, MutableList<Int>>()

    fun add(event: ParticleEvent, origin: LorenzVec, tick: Int) {
        val type = with(RecordParticlesCommand) { event.getTypeIdentifier() }.toString()
        val position = (event.location - origin).roundTo(2)
        val shape = RecordedParticle(
            type,
            listOf(position.x, position.y, position.z),
            event.count,
            listOf(event.xSpeed, event.ySpeed, event.zSpeed),
            listOf(event.offset.x, event.offset.y, event.offset.z),
        )
        ticksByShape.getOrPut(shape) { CopyOnWriteArrayList() } += tick
    }

    fun export(): List<RecordedParticle> = ticksByShape.map { (shape, ticks) ->
        val bursts = ticks.groupingBy { it }.eachCount()
        val gaps = bursts.keys.sorted().zipWithNext { earlier, later -> later - earlier }
        shape.copy(perBurst = mostCommon(bursts.values), intervalTicks = mostCommon(gaps))
    }

    private fun mostCommon(values: Collection<Int>): Int = values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0
}
