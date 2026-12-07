package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.skyblockapi.DataSourceType
import at.hannibal2.skyhanni.api.skyblockapi.TemperatureCapability
import at.hannibal2.skyhanni.api.skyblockapi.TemperatureProvider
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.IslandTypeTag
import at.hannibal2.skyhanni.data.MiningApi
import at.hannibal2.skyhanni.events.ColdUpdateEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.player.PlayerDeathEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import kotlin.math.absoluteValue
import kotlin.time.Duration.Companion.seconds

/**
 * SkyHanni's own cold and heat tracking, from the scoreboard and chat. Keeps tracking while it is not the source.
 */
@SkyHanniModule
object TemperatureApi : TemperatureProvider<DataSourceType.Skyhanni>() {
    override val capabilities = TemperatureCapability.entries.toSet()

    override var cold = 0
        private set
    override var heat = 0
        private set
    override var heatDisplay: String? = null
        private set
    override var lastColdReset = SimpleTimeMark.farPast()
        private set

    private var lastColdUpdate = SimpleTimeMark.farPast()
    private var lastHeatUpdate = SimpleTimeMark.farPast()

    @HandleEvent(onlyOnIslandTypeTag = [IslandTypeTag.IS_COLD])
    private fun onColdScoreboard(event: ScoreboardUpdateEvent) {
        var found = false
        if (MiningApi.inColdArea()) {
            MiningApi.coldPattern.firstMatcher(event.new) {
                found = true
                val newCold = group("cold").toInt().absoluteValue
                if (newCold != cold) updateCold(newCold)
            }
        }
        if (!found) resetCold()
    }

    @HandleEvent(onlyOnIsland = IslandType.CRYSTAL_HOLLOWS)
    private fun onHeatScoreboard(event: ScoreboardUpdateEvent) {
        var found = false
        MiningApi.heatPattern.firstMatcher(event.new) {
            found = true
            val newHeat = group("heat")
            heatDisplay = group("scoreboard").takeIf { it.isNotEmpty() }
            if (newHeat == "IMMUNE") updateHeat(0)
            else if (newHeat.toInt() != heat) updateHeat(newHeat.toInt())
        }
        if (found) return
        if (heat != 0) updateHeat(0)
        heatDisplay = null
    }

    @HandleEvent(onlyOnIslandTypeTag = [IslandTypeTag.IS_COLD])
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!MiningApi.coldResetPattern.matches(event.message)) return
        updateCold(0)
        lastColdReset = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onPlayerDeath(event: PlayerDeathEvent.Allow) {
        if (!event.isSelf) return
        updateCold(0)
        updateHeat(0)
        lastColdReset = SimpleTimeMark.now()
        lastHeatUpdate = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onAreaChange() {
        if (!MiningApi.inColdArea()) resetCold()
    }

    @HandleEvent
    private fun onWorldChange() {
        if (cold != 0) updateCold(0)
        lastColdReset = SimpleTimeMark.now()
    }

    private fun resetCold() {
        if (cold == 0) return
        updateCold(0)
        lastColdReset = SimpleTimeMark.now()
    }

    private fun updateCold(newCold: Int) {
        if (cold == 0 && lastColdUpdate.passedSince() < 1.seconds) return
        lastColdUpdate = SimpleTimeMark.now()
        if (isActive) ColdUpdateEvent(newCold).post()
        cold = newCold
    }

    private fun updateHeat(newHeat: Int) {
        if (heat == 0 && lastHeatUpdate.passedSince() < 1.seconds) return
        lastHeatUpdate = SimpleTimeMark.now()
        heat = newHeat
    }
}
