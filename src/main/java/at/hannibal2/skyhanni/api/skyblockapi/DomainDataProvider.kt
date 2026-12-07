package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.skyblockapi.DataSource.Companion.resolve
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.VirtualEnumEntry

/**
 * The source S's implementation of the data domain D. C lists every value of the domain, capabilities the ones answered.
 */
abstract class DomainDataProvider<D : DataDomainType, C, S : DataSourceType> where C : Enum<C>, C : DomainCapability<D> {

    val domain: DataDomain = DataDomainType.entryOf(this, DomainDataProvider::class.java.typeParameters[0])
    val source: DataSource = DataSourceType.entryOf(this, DomainDataProvider::class.java.typeParameters[2])

    val isActive: Boolean get() = domain.resolve() == source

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
abstract class TemperatureProvider<S : DataSourceType> : DomainDataProvider<DataDomainType.Temperature, TemperatureCapability, S>() {
    abstract val cold: Int
    abstract val heat: Int
    abstract val heatDisplay: String?
    abstract val lastColdReset: SimpleTimeMark

    init {
        register(this)
    }

    override fun TemperatureCapability.read(): Any? = when (this) {
        TemperatureCapability.COLD -> cold
        TemperatureCapability.HEAT -> heat
        TemperatureCapability.HEAT_DISPLAY -> heatDisplay
        TemperatureCapability.COLD_RESET_TIME -> lastColdReset
    }

    companion object : ProviderSlot<DataDomainType.Temperature, TemperatureCapability, TemperatureProvider<*>>() {
        val cold: Int get() = providing<TemperatureCapabilityType.Cold>().cold
        val heat: Int get() = providing<TemperatureCapabilityType.Heat>().heat
        val heatDisplay: String? get() = providing<TemperatureCapabilityType.HeatDisplay>().heatDisplay
        val lastColdReset: SimpleTimeMark get() = providing<TemperatureCapabilityType.ColdResetTime>().lastColdReset
    }
}

/**
 * Where the player is on the Hypixel network.
 */
abstract class LocationProvider<S : DataSourceType> : DomainDataProvider<DataDomainType.Location, LocationCapability, S>() {
    abstract val inHypixel: Boolean
    abstract val inSkyblock: Boolean
    abstract val island: IslandType
    abstract val serverId: String?
    abstract val isGuest: Boolean

    init {
        register(this)
    }

    override fun LocationCapability.read(): Any? = when (this) {
        LocationCapability.ON_HYPIXEL -> inHypixel
        LocationCapability.IN_SKYBLOCK -> inSkyblock
        LocationCapability.ISLAND -> island
        LocationCapability.SERVER_ID -> serverId
        LocationCapability.GUEST -> isGuest
    }

    companion object : ProviderSlot<DataDomainType.Location, LocationCapability, LocationProvider<*>>()
}
