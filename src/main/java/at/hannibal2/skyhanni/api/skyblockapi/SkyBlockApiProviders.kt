package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.ColdUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import tech.thatgravyboat.skyblockapi.api.area.mining.GlaciteAPI
import tech.thatgravyboat.skyblockapi.api.area.mining.HollowsAPI
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI

/**
 * Cold and heat as tracked by SkyBlockAPI. It has no cold event, so the bridge asks coldUpdate.
 */
@SkyHanniModule
object SkyBlockApiTemperatureProvider : TemperatureProvider<DataSourceType.SkyblockApi>() {
    override val capabilities = setOf(TemperatureCapability.COLD, TemperatureCapability.HEAT)

    override val cold: Int get() = GlaciteAPI.cold
    override val heat: Int get() = HollowsAPI.heat ?: 0
    override val heatDisplay: String get() = unsupported<TemperatureCapabilityType.HeatDisplay>()
    override val lastColdReset: SimpleTimeMark get() = unsupported<TemperatureCapabilityType.ColdResetTime>()

    private var lastCold = 0
    fun coldUpdate(): ColdUpdateEvent? = cold.takeIf { it != lastCold }?.let { newCold ->
        ColdUpdateEvent(newCold).also { lastCold = newCold }
    }
}

/**
 * Location as tracked by SkyBlockAPI. Islands map by Hypixel mode id, guest islands by its separate flag.
 */
@SkyHanniModule
object SkyBlockApiLocationProvider : LocationProvider<DataSourceType.SkyblockApi>() {
    override val capabilities = LocationCapability.entries.toSet()

    override val inHypixel: Boolean get() = LocationAPI.onHypixel
    override val inSkyblock: Boolean get() = LocationAPI.isOnSkyBlock
    override val serverId: String? get() = LocationAPI.serverId
    override val isGuest: Boolean get() = LocationAPI.isGuest

    override val island: IslandType get() {
        val island = LocationAPI.island?.let { IslandType.getByIdOrUnknown(it.id) } ?: return IslandType.NONE
        return if (isGuest) island.guestVariant() else island
    }
}
