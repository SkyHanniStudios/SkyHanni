package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiJoinEvent
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiServerChangeEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import net.hypixel.data.region.Environment
import net.minecraft.util.FormattedCharSequence.forward
import tech.thatgravyboat.skyblockapi.api.SkyBlockAPI
import tech.thatgravyboat.skyblockapi.api.events.base.SkyBlockEvent
import tech.thatgravyboat.skyblockapi.api.events.hypixel.HypixelJoinEvent
import tech.thatgravyboat.skyblockapi.api.events.hypixel.ServerChangeEvent

/**
 * Forwards one SkyBlockAPI event as a SkyHanni event while SkyBlockAPI is the source of the domain. Catches all errors.
 */
class SkyBlockApiEventBridge<Theirs : SkyBlockEvent> @PublishedApi internal constructor(
    private val type: Class<Theirs>,
    private val domain: DataDomain,
    private val translate: (Theirs) -> SkyHanniEvent,
) {
    @SkyHanniModule
    companion object {
        private val bridges = listOf(
            SkyBlockApiEventBridge<HypixelJoinEvent>(DataDomain.HYPIXEL_PACKETS) {
                HypixelApiJoinEvent(it.environment != Environment.PRODUCTION)
            },
            SkyBlockApiEventBridge<ServerChangeEvent>(DataDomain.HYPIXEL_PACKETS) {
                HypixelApiServerChangeEvent(it.name, it.type, it.lobby, it.mode, it.map)
            },
        )

        @HandleEvent
        private fun onPreInitFinished() {
            bridges.forEach {
                SkyBlockAPI.eventBus.register(it.type, callback = it::forward)
            }
        }

        inline operator fun <reified Theirs : SkyBlockEvent> invoke(
            domain: DataDomain,
            noinline translate: (Theirs) -> SkyHanniEvent,
        ) = SkyBlockApiEventBridge(Theirs::class.java, domain, translate)
    }

    private fun forward(event: Theirs) = runCatching {
        if (!DataSources.isActive(domain, DataSource.SKYBLOCK_API)) return@runCatching null
        translate(event).post()
    }.onFailure { e ->
        ErrorManager.logErrorWithData(
            e, "Failed forwarding a SkyBlockAPI event",
            "event" to type.name,
            "domain" to domain,
        )
    }
}
