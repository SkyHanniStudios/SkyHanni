package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.skyhannimodule.VirtualEnum

sealed interface DomainCapability<D : DataDomainType>

@VirtualEnum
enum class TemperatureCapability : DomainCapability<DataDomainType.Temperature> {
    COLD,
    HEAT,
    HEAT_DISPLAY,
    COLD_RESET_TIME,
}

@VirtualEnum
enum class LocationCapability : DomainCapability<DataDomainType.Location> {
    ON_HYPIXEL,
    IN_SKYBLOCK,
    ISLAND,
    SERVER_ID,
    GUEST,
}
