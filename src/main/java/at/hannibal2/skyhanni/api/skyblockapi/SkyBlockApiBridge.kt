package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.api.skyblockapi.DataSource.Companion.resolve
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
import kotlin.reflect.KClass

/**
 * Feeds the data domain D from SkyBlockAPI events while SkyBlockAPI is its source. A module extends this, names the
 * events and translates them. Creating it registers it. Listens last, so the library has updated its own state.
 */
abstract class SkyBlockApiBridge<D : DataDomainType>(vararg events: KClass<out SkyBlockEvent>) {

    private val domain: DataDomain = DataDomainType.entryOf(this, SkyBlockApiBridge::class.java.typeParameters[0])

    init {
        events.forEach { type ->
            SkyBlockAPI.eventBus.register(type.java, Subscription.LOWEST) { forward(it) }
        }
    }

    protected abstract fun translate(event: SkyBlockEvent): SkyHanniEvent?

    private fun forward(event: SkyBlockEvent) = runCatching {
        if (domain.resolve() != DataSource.SKYBLOCK_API) return@runCatching null
        translate(event)?.post()
    }.onFailure { e ->
        ErrorManager.logErrorWithData(
            e, "Failed forwarding a SkyBlockAPI event",
            "event" to event.javaClass.name,
            "domain" to domain,
        )
    }
}

@SkyHanniModule
object SkyBlockApiHypixelPacketBridge : SkyBlockApiBridge<DataDomainType.HypixelPackets>(
    HypixelJoinEvent::class,
    ServerChangeEvent::class,
) {
    override fun translate(event: SkyBlockEvent): SkyHanniEvent? = when (event) {
        is HypixelJoinEvent -> HypixelApiJoinEvent(event.environment != Environment.PRODUCTION)
        is ServerChangeEvent -> HypixelApiServerChangeEvent(event.name, event.type, event.lobby, event.mode, event.map)
        else -> null
    }
}

@SkyHanniModule
object SkyBlockApiTemperatureBridge : SkyBlockApiBridge<DataDomainType.Temperature>(
    ScoreboardUpdateEvent::class,
    ServerChangeEvent::class,
    ServerDisconnectEvent::class,
) {
    override fun translate(event: SkyBlockEvent): SkyHanniEvent? = SkyBlockApiTemperatureProvider.coldUpdate()
}
