package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.skyhannimodule.VirtualEnum
import at.hannibal2.skyhanni.utils.SimpleTimeMark

sealed interface DomainCapability<D : DataDomainType>

@VirtualEnum
enum class TemperatureCapability : DomainCapability<DataDomainType.Temperature> {
    COLD,
    HEAT,
    HEAT_DISPLAY,
    COLD_RESET_TIME,
}

/**
 * Cold in the Glacite areas and heat in the Crystal Hollows.
 */
abstract class TemperatureProvider : DataProvider<DataDomainType.Temperature, TemperatureCapability>() {
    abstract val cold: Int
    abstract val heat: Int
    abstract val heatDisplay: String?
    abstract val lastColdReset: SimpleTimeMark

    override fun TemperatureCapability.read(): Any? = when (this) {
        TemperatureCapability.COLD -> cold
        TemperatureCapability.HEAT -> heat
        TemperatureCapability.HEAT_DISPLAY -> heatDisplay
        TemperatureCapability.COLD_RESET_TIME -> lastColdReset
    }
}

@VirtualEnum
enum class LocationCapability : DomainCapability<DataDomainType.Location> {
    ON_HYPIXEL,
    IN_SKYBLOCK,
    ISLAND,
    SERVER_ID,
    GUEST,
}

/**
 * Where the player is on the Hypixel network.
 */
abstract class LocationProvider : DataProvider<DataDomainType.Location, LocationCapability>() {
    abstract val onHypixel: Boolean
    abstract val inSkyBlock: Boolean
    abstract val island: IslandType
    abstract val serverId: String?
    abstract val isGuest: Boolean

    override fun LocationCapability.read(): Any? = when (this) {
        LocationCapability.ON_HYPIXEL -> onHypixel
        LocationCapability.IN_SKYBLOCK -> inSkyBlock
        LocationCapability.ISLAND -> island
        LocationCapability.SERVER_ID -> serverId
        LocationCapability.GUEST -> isGuest
    }
}
