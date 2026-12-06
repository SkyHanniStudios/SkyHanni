package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.utils.SimpleTimeMark

enum class ClimateCapability {
    COLD,
    HEAT,
    HEAT_DISPLAY,
    COLD_RESET_TIME,
}

/**
 * Cold in the Glacite areas and heat in the Crystal Hollows.
 */
interface TemperatureProvider : DataProvider<ClimateCapability> {
    val cold: Int
    val heat: Int
    val heatDisplay: String?
    val lastColdReset: SimpleTimeMark

    override fun read(capability: ClimateCapability): Any? = when (capability) {
        ClimateCapability.COLD -> cold
        ClimateCapability.HEAT -> heat
        ClimateCapability.HEAT_DISPLAY -> heatDisplay
        ClimateCapability.COLD_RESET_TIME -> lastColdReset
    }
}

enum class LocationCapability {
    ON_HYPIXEL,
    IN_SKYBLOCK,
    ISLAND,
    SERVER_ID,
    GUEST,
}

/**
 * Where the player is on the Hypixel network.
 */
interface LocationProvider : DataProvider<LocationCapability> {
    val onHypixel: Boolean
    val inSkyBlock: Boolean
    val island: IslandType
    val serverId: String?
    val isGuest: Boolean

    override fun read(capability: LocationCapability): Any? = when (capability) {
        LocationCapability.ON_HYPIXEL -> onHypixel
        LocationCapability.IN_SKYBLOCK -> inSkyBlock
        LocationCapability.ISLAND -> island
        LocationCapability.SERVER_ID -> serverId
        LocationCapability.GUEST -> isGuest
    }
}
