package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object EventCounter {

    private val config get() = SkyHanniMod.feature.dev.debug

    private val map = mutableMapOf<String, Int>()
    private var lastUpdate = SimpleTimeMark.farPast()

    private var enabled = false

    @HandleEvent
    fun onSecondPassed(event: SecondPassedEvent) {
        enabled = SkyBlockUtils.onHypixel && config.eventCounter
    }

    fun count(eventName: String) {
        if (!enabled) return

        map.addOrPut(eventName, 1)

        if (lastUpdate == SimpleTimeMark.farPast()) {
            lastUpdate = SimpleTimeMark.now()
        }

        if (lastUpdate.passedSince() > 1.seconds) {
            lastUpdate = SimpleTimeMark.now()

            print(map)

            map.clear()
        }
    }

    private fun print(map: MutableMap<String, Int>) {
        var total = 0
        SkyHanniLogger.logger.info(
            buildString {
                appendLine()
                for ([name, amount] in map.entries.sortedBy { it.value }) {
                    appendLine("$name (${amount.addSeparators()} times)")
                    total += amount
                }
                appendLine()
                append("total: ${total.addSeparators()}")
            }
        )
    }
}
