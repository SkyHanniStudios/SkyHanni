package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.skyblockapi.DataDomainType
import at.hannibal2.skyhanni.api.skyblockapi.DataSource
import at.hannibal2.skyhanni.api.skyblockapi.DataSourceType
import at.hannibal2.skyhanni.api.skyblockapi.ProviderSlot
import at.hannibal2.skyhanni.api.skyblockapi.SkyBlockApiTemperatureProvider
import at.hannibal2.skyhanni.api.skyblockapi.TemperatureCapability
import at.hannibal2.skyhanni.api.skyblockapi.TemperatureCapabilityType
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
 * Cold and heat of the player. Owns SkyHanni's own tracking and the choice between it and SkyBlockAPI.
 */
@SkyHanniModule
object TemperatureApi {

    private object OwnTemperature : TemperatureProvider() {
        override val capabilities = TemperatureCapability.entries.toSet()

        override var cold = 0
        override var heat = 0
        override var heatDisplay: String? = null
        override var lastColdReset = SimpleTimeMark.farPast()
    }

    private val slot = ProviderSlot(OwnTemperature, SkyBlockApiTemperatureProvider)

    private var lastColdUpdate = SimpleTimeMark.farPast()
    private var lastHeatUpdate = SimpleTimeMark.farPast()

    val cold: Int get() = slot.providing<TemperatureCapabilityType.Cold>().cold
    val heat: Int get() = slot.providing<TemperatureCapabilityType.Heat>().heat
    val heatDisplay: String? get() = slot.providing<TemperatureCapabilityType.HeatDisplay>().heatDisplay
    val lastColdReset: SimpleTimeMark get() = slot.providing<TemperatureCapabilityType.ColdResetTime>().lastColdReset

    @HandleEvent(onlyOnIslandTypeTag = [IslandTypeTag.IS_COLD])
    private fun onColdScoreboard(event: ScoreboardUpdateEvent) {
        var found = false
        if (MiningApi.inColdArea()) {
            MiningApi.coldPattern.firstMatcher(event.new) {
                found = true
                val newCold = group("cold").toInt().absoluteValue
                if (newCold != OwnTemperature.cold) updateCold(newCold)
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
            OwnTemperature.heatDisplay = group("scoreboard").takeIf { it.isNotEmpty() }
            if (newHeat == "IMMUNE") updateHeat(0)
            else if (newHeat.toInt() != OwnTemperature.heat) updateHeat(newHeat.toInt())
        }
        if (found) return
        if (OwnTemperature.heat != 0) updateHeat(0)
        OwnTemperature.heatDisplay = null
    }

    @HandleEvent(onlyOnIslandTypeTag = [IslandTypeTag.IS_COLD])
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!MiningApi.coldResetPattern.matches(event.message)) return
        updateCold(0)
        OwnTemperature.lastColdReset = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onPlayerDeath(event: PlayerDeathEvent.Allow) {
        if (!event.isSelf) return
        updateCold(0)
        updateHeat(0)
        OwnTemperature.lastColdReset = SimpleTimeMark.now()
        lastHeatUpdate = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onAreaChange() {
        if (!MiningApi.inColdArea()) resetCold()
    }

    @HandleEvent
    private fun onWorldChange() {
        if (OwnTemperature.cold != 0) updateCold(0)
        OwnTemperature.lastColdReset = SimpleTimeMark.now()
    }

    private fun resetCold() {
        if (OwnTemperature.cold == 0) return
        updateCold(0)
        OwnTemperature.lastColdReset = SimpleTimeMark.now()
    }

    private fun updateCold(newCold: Int) {
        if (OwnTemperature.cold == 0 && lastColdUpdate.passedSince() < 1.seconds) return
        lastColdUpdate = SimpleTimeMark.now()
        if (DataSource.isActive<DataDomainType.Temperature, DataSourceType.Skyhanni>()) ColdUpdateEvent(newCold).post()
        OwnTemperature.cold = newCold
    }

    private fun updateHeat(newHeat: Int) {
        if (OwnTemperature.heat == 0 && lastHeatUpdate.passedSince() < 1.seconds) return
        lastHeatUpdate = SimpleTimeMark.now()
        OwnTemperature.heat = newHeat
    }
}
