package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.dev.DataSourcesConfig
import at.hannibal2.skyhanni.data.jsonobjects.repo.DisabledApiJson
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.skyhannimodule.VirtualEnum
import at.hannibal2.skyhanni.utils.EnumUtils
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings

/**
 * The two implementations that can feed a data domain.
 */
@VirtualEnum
enum class DataSource(private val label: String) {
    SKYHANNI("SkyHanni"),
    SKYBLOCK_API("SkyBlockAPI"),
    ;

    val other: DataSource get() = if (this == SKYHANNI) SKYBLOCK_API else SKYHANNI

    override fun toString() = label

    /**
     * Decides which implementation feeds each data domain: the config choice, unless the repo disabled that source.
     */
    @SkyHanniModule
    companion object {
        private val config get() = SkyHanniMod.feature.dev.dataSources
        private val slots = mutableListOf<ProviderSlot<*, *, *>>()
        private val repoReloadCoroutine = CoroutineSettings("data sources repo reload")

        fun <S : ProviderSlot<*, *, *>> register(slot: S): S = slot.also { slots.add(it) }

        @Volatile
        private var disabled = emptyMap<DataDomain, DataSource>()

        fun DataDomain.resolve(): DataSource = this.choice(config).let {
            if (disabled[this] == it) it.other else it
        }

        fun <P> DataDomain.pick(skyHanni: P, library: P): P = when (resolve()) {
            SKYHANNI -> skyHanni
            SKYBLOCK_API -> library
        }

        inline fun <reified D : DataDomainType> resolve(): DataSource = DataDomainType.entryOf<D>().resolve()

        inline fun <reified D : DataDomainType, reified S : DataSourceType> isActive(): Boolean =
            resolve<D>() == DataSourceType.entryOf<S>()

        @HandleEvent
        private fun onRepoReload(event: RepositoryReloadEvent) = repoReloadCoroutine.launch {
            val data = event.getConstantAsync<DisabledApiJson>("misc/DisabledApi").dataSources.orEmpty()
            disabled = data.mapNotNull { (domainName, sourceName) ->
                val domain = EnumUtils.enumValueOfOrNull<DataDomain>(domainName) ?: return@mapNotNull null
                val source = EnumUtils.enumValueOfOrNull<DataSource>(sourceName) ?: return@mapNotNull null
                domain to source
            }.toMap()
        }

        @HandleEvent
        private fun onDebugDataCollect(event: DebugDataCollectEvent) {
            event.title("Data Sources")
            event.addIrrelevant {
                DataDomain.entries.forEach {
                    add("${it.displayName}: ${it.resolve()}, repo disabled: ${disabled[it]}")
                }
                slots.forEach { slot ->
                    slot.mismatches().forEach { add("mismatch ${slot.domain.displayName}: $it") }
                }
            }
        }
    }
}

/**
 * One area of game state. Without a config option a domain is compare only and SkyHanni stays its source.
 */
@VirtualEnum
enum class DataDomain(val displayName: String, private val configChoice: ((DataSourcesConfig) -> DataSource)?) {
    HYPIXEL_PACKETS("Hypixel Packets", { it.hypixelPackets }),
    TEMPERATURE("Cold and Heat", { it.climate }),
    LOCATION("Location", null),
    ;

    fun choice(config: DataSourcesConfig): DataSource = configChoice?.invoke(config) ?: DataSource.SKYHANNI
}
