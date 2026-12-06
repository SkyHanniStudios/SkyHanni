package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.api.skyblockapi.DataSources.isActive
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiJoinEvent
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiServerChangeEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import net.hypixel.data.region.Environment
import tech.thatgravyboat.skyblockapi.api.SkyBlockAPI
import tech.thatgravyboat.skyblockapi.api.events.base.SkyBlockEvent
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.hypixel.HypixelJoinEvent
import tech.thatgravyboat.skyblockapi.api.events.hypixel.ServerChangeEvent
import tech.thatgravyboat.skyblockapi.api.events.info.ScoreboardUpdateEvent
import tech.thatgravyboat.skyblockapi.api.events.location.ServerDisconnectEvent

/**
 * Forwards one SkyBlockAPI event as a SkyHanni event while SkyBlockAPI is the source of the domain. Catches all errors.
 */
class SkyBlockApiBridge<Theirs : SkyBlockEvent> @PublishedApi internal constructor(
    private val type: Class<Theirs>,
    private val domain: DataDomain,
    private val translate: (Theirs) -> SkyHanniEvent?,
) {
    @SkyHanniModule
    companion object {
        private val bridges = listOf(
            SkyBlockApiBridge<HypixelJoinEvent>(DataDomain.HYPIXEL_PACKETS) {
                HypixelApiJoinEvent(it.environment != Environment.PRODUCTION)
            },
            SkyBlockApiBridge<ServerChangeEvent>(DataDomain.HYPIXEL_PACKETS) {
                HypixelApiServerChangeEvent(it.name, it.type, it.lobby, it.mode, it.map)
            },
            SkyBlockApiBridge<ScoreboardUpdateEvent>(DataDomain.TEMPERATURE) { SkyBlockApiTemperatureProvider.coldUpdate() },
            SkyBlockApiBridge<ServerChangeEvent>(DataDomain.TEMPERATURE) { SkyBlockApiTemperatureProvider.coldUpdate() },
            SkyBlockApiBridge<ServerDisconnectEvent>(DataDomain.TEMPERATURE) { SkyBlockApiTemperatureProvider.coldUpdate() },
        )

        @HandleEvent
        private fun onPreInitFinished() {
            bridges.forEach {
                SkyBlockAPI.eventBus.register(it.type, Subscription.LOWEST, callback = it::forward)
            }
        }

        inline operator fun <reified Theirs : SkyBlockEvent> invoke(
            domain: DataDomain,
            noinline translate: (Theirs) -> SkyHanniEvent?,
        ) = SkyBlockApiBridge(Theirs::class.java, domain, translate)
    }

    private fun forward(event: Theirs) = runCatching {
        if (!domain.isActive(DataSource.SKYBLOCK_API)) return@runCatching null
        translate(event)?.post()
    }.onFailure { e ->
        ErrorManager.logErrorWithData(
            e, "Failed forwarding a SkyBlockAPI event",
            "event" to type.name,
            "domain" to domain,
        )
    }
}
