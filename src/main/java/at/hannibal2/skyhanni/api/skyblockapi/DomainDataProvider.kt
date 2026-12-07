package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.VirtualEnumEntry

/**
 * One implementation of the data domain D. C lists every value of that domain, capabilities the ones answered here.
 */
abstract class DomainDataProvider<D : DataDomainType, C> where C : Enum<C>, C : DomainCapability<D> {
    abstract val capabilities: Set<C>

    abstract fun C.read(): Any?

    fun C.unsupported(): Nothing = ErrorManager.skyHanniError(
        "Data provider was asked for a value it does not support",
        "provider" to this@DomainDataProvider.javaClass.name,
        "capability" to this,
    )

    inline fun <reified V : VirtualEnumEntry<C>> read(): Any? = VirtualEnumEntry.entryOf<C, V>().read()
    inline fun <reified V : VirtualEnumEntry<C>> unsupported(): Nothing = VirtualEnumEntry.entryOf<C, V>().unsupported()
}

/**
 * Cold in the Glacite areas and heat in the Crystal Hollows.
 */
abstract class TemperatureProvider : DomainDataProvider<DataDomainType.Temperature, TemperatureCapability>() {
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

/**
 * Where the player is on the Hypixel network.
 */
abstract class LocationProvider : DomainDataProvider<DataDomainType.Location, LocationCapability>() {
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
