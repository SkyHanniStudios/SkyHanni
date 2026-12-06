package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.config.features.dev.DataSourcesConfig

/**
 * The two implementations that can feed a data domain.
 */
enum class DataSource(private val label: String) {
    SKYHANNI("SkyHanni"),
    SKYBLOCK_API("SkyBlockAPI"),
    ;

    val other: DataSource get() = if (this == SKYHANNI) SKYBLOCK_API else SKYHANNI

    override fun toString() = label
}

/**
 * What a user or developer picks for one domain. DEFAULT defers to the repo default, then the code default.
 */
enum class DataSourceChoice(private val label: String, val source: DataSource?) {
    DEFAULT("Default", null),
    SKYHANNI("SkyHanni", DataSource.SKYHANNI),
    SKYBLOCK_API("SkyBlockAPI", DataSource.SKYBLOCK_API),
    ;

    override fun toString() = label
}

/**
 * One selectable area of game state. Without a config option a domain is compare only and SkyHanni stays its source.
 */
enum class DataDomain(val displayName: String, private val configChoice: ((DataSourcesConfig) -> DataSourceChoice)?) {
    HYPIXEL_PACKETS("Hypixel Packets", { it.hypixelPackets }),
    CLIMATE("Cold and Heat", { it.climate }),
    LOCATION("Location", null),
    ;

    val selectable: Boolean get() = configChoice != null

    fun userChoice(config: DataSourcesConfig): DataSource? = configChoice?.invoke(config)?.source
}
