package at.hannibal2.skyhanni.test.command.record

import at.hannibal2.skyhanni.events.WorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import kotlin.collections.iterator

/**
 * Abstract class for world-recording commands, extending [RecordCommand] with world rendering support.
 * Use this for events that have a world location, providing in-world visualization of recorded events.
 *
 * @param T The type of event to record, which must extend [WorldEvent].
 * @param K The type of identifier used to categorize the recorded events.
 * @param onlyOnSkyblock If true, the command will only work in SkyBlock.
 * @param commonName The singular name of the recorded event.
 * @param commonNamePlural The plural name of the recorded event.
 */
abstract class RecordWorldCommand<T : WorldEvent, K>(
    onlyOnSkyblock: Boolean = true,
    commonName: String,
    commonNamePlural: String = commonName + "s",
) : RecordEventCommand<T, K>(onlyOnSkyblock, commonName, commonNamePlural) {

    abstract fun T.formatForWorldRender(): String

    private var worldRecorded: Map<LorenzVec, List<T>> = emptyMap()

    private fun SkyHanniRenderWorldEvent.drawSingleInWorld(vec: LorenzVec, event: T) {
        drawDynamicText(vec, "§7§l${event.getTypeIdentifier()}", 0.8)
        drawDynamicText(
            vec.down(0.2),
            event.formatForWorldRender(),
            scaleMultiplier = 0.8,
        )
    }

    private fun SkyHanniRenderWorldEvent.drawMultipleInWorld(vec: LorenzVec, events: List<T>) {
        drawDynamicText(vec, "§e${events.size} $commonNamePlural", 0.8)
        var offset = 0.2
        events.groupBy { it.getTypeIdentifier() }.forEach { [groupName, groupEvents] ->
            drawDynamicText(vec.down(offset), "§7§l$groupName §7(§e${groupEvents.size}§7)", 0.8)
            offset += 0.2
        }
    }

    internal fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isActive) return
        for ([vec, eventList] in worldRecorded) {
            if (eventList.isEmpty()) continue
            else if (eventList.size != 1) event.drawMultipleInWorld(vec, eventList)
            else event.drawSingleInWorld(vec, eventList.first())
        }
    }

    override fun onTickExtensions(recent: List<T>) {
        worldRecorded = recent.groupBy { it.location }
    }
}
