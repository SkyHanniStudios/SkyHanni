package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.arguments.EnumArgumentType
import at.hannibal2.skyhanni.data.jsonobjects.repo.DisabledApiJson
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.EnumUtils
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Picks the implementation feeding each data domain: /shdatasource override, config, repo default, then SkyHanni.
 */
@SkyHanniModule
object DataSources {

    private val config get() = SkyHanniMod.feature.dev.dataSources
    private val logger = SkyHanniLogger("debug/data_sources")
    private val repoReloadCoroutine = CoroutineSettings("data sources repo reload")

    private val slots = CopyOnWriteArrayList<ProviderSlot<*, *>>()
    private val overrides = ConcurrentHashMap<DataDomain, DataSource>()
    private val unconfirmedMismatches = mutableMapOf<DataDomain, List<String>>()
    private val reportedMismatches = mutableMapOf<DataDomain, List<String>>()

    @Volatile
    private var repoDefaults = emptyMap<DataDomain, DataSource>()

    fun <S : ProviderSlot<*, *>> register(slot: S): S = slot.also { slots.add(it) }

    fun resolve(domain: DataDomain): DataSource {
        if (!domain.selectable) return DataSource.SKYHANNI
        return overrides[domain] ?: domain.userChoice(config) ?: repoDefaults[domain] ?: DataSource.SKYHANNI
    }

    fun isActive(domain: DataDomain, source: DataSource): Boolean = resolve(domain) == source

    @HandleEvent
    private fun onTick() {
        slots.forEach { it.tick() }
    }

    @HandleEvent
    private fun onSecondPassed() {
        if (!config.compare) return
        for (slot in slots) {
            val domain = slot.domain
            val current = slot.mismatches()
            val confirmed = current.filter { it in unconfirmedMismatches[domain].orEmpty() }
            unconfirmedMismatches[domain] = current
            if (confirmed == reportedMismatches[domain].orEmpty()) continue
            reportedMismatches[domain] = confirmed
            val text = confirmed.takeIf { it.isNotEmpty() }?.joinToString() ?: "in agreement"
            logger.log("${domain.displayName}: $text")
            ChatUtils.debug("Data source compare, ${domain.displayName}: $text")
        }
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) = repoReloadCoroutine.launch {
        val data = event.getConstantAsync<DisabledApiJson>("misc/DisabledApi").dataSources.orEmpty()
        repoDefaults = buildMap {
            for ((domainName, sourceName) in data) {
                val domain = EnumUtils.enumValueOfOrNull<DataDomain>(domainName) ?: continue
                put(domain, EnumUtils.enumValueOfOrNull<DataSource>(sourceName) ?: continue)
            }
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shdatasource") {
            description = "Overrides which implementation feeds a data domain until the game closes. " +
                "Run without arguments to list the current sources."
            category = CommandCategory.DEVELOPER_DEBUG
            arg("domain", EnumArgumentType.lowercase<DataDomain>()) { domainArg ->
                argCallback("source", EnumArgumentType.lowercase<DataSourceChoice>()) { choice ->
                    setOverride(getArg(domainArg), choice)
                }
            }
            simpleCallback {
                ChatUtils.chat("Data sources:\n" + describe().joinToString("\n"))
            }
        }
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Data Sources")
        event.addIrrelevant {
            addAll(describe())
            for (slot in slots) {
                slot.mismatches().forEach { add("mismatch ${slot.domain.displayName}: $it") }
            }
        }
    }

    private fun setOverride(domain: DataDomain, choice: DataSourceChoice) {
        if (!domain.selectable) {
            ChatUtils.userError("${domain.displayName} is compare only, SkyHanni stays its source.")
            return
        }
        val source = choice.source
        if (source == null) overrides.remove(domain) else overrides[domain] = source
        ChatUtils.chat("${domain.displayName} now uses ${resolve(domain)}.")
    }

    private fun describe(): List<String> = DataDomain.entries.map { domain ->
        val reason = when {
            !domain.selectable -> "compare only"
            overrides.containsKey(domain) -> "session override"
            domain.userChoice(config) != null -> "config"
            domain in repoDefaults -> "repo default"
            else -> "code default"
        }
        "${domain.displayName}: ${resolve(domain)} ($reason)"
    }
}
