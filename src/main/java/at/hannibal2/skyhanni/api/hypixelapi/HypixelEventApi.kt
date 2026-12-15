package at.hannibal2.skyhanni.api.hypixelapi

import at.hannibal2.skyhanni.api.skyblockapi.DataDomainType
import at.hannibal2.skyhanni.api.skyblockapi.DataSource
import at.hannibal2.skyhanni.api.skyblockapi.DataSourceType
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiJoinEvent
import at.hannibal2.skyhanni.events.hypixel.modapi.HypixelApiServerChangeEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import net.hypixel.data.region.Environment
import net.hypixel.modapi.HypixelModAPI
import net.hypixel.modapi.packet.impl.clientbound.ClientboundHelloPacket
import net.hypixel.modapi.packet.impl.clientbound.event.ClientboundLocationPacket
import net.hypixel.modapi.packet.impl.serverbound.ServerboundVersionedPacket
import kotlin.jvm.optionals.getOrNull

@SkyHanniModule
object HypixelEventApi {

    private val modApi: HypixelModAPI = HypixelModAPI.getInstance()

    init {
        modApi.subscribeToEventPacket(ClientboundLocationPacket::class.java)
        modApi.createHandler(ClientboundHelloPacket::class.java, ::onHelloPacket)
        modApi.createHandler(ClientboundLocationPacket::class.java, ::onLocationPacket)
    }

    private fun isSource() = DataSource.isActive<DataDomainType.HypixelPackets, DataSourceType.Skyhanni>()

    private fun onHelloPacket(packet: ClientboundHelloPacket) {
        if (!isSource()) return
        val isAlpha = packet.environment != Environment.PRODUCTION
        HypixelApiJoinEvent(isAlpha).post()
    }

    private fun onLocationPacket(packet: ClientboundLocationPacket) {
        if (!isSource()) return
        HypixelApiServerChangeEvent(
            packet.serverName,
            packet.serverType.getOrNull(),
            packet.lobbyName.getOrNull(),
            packet.mode.getOrNull(),
            packet.map.getOrNull(),
        ).post()
    }

    fun sendPacket(packet: ServerboundVersionedPacket) {
        // TODO cache the error, or investigate further.
        try {
            modApi.sendPacket(packet)
        } catch (_: Exception) {
        }
    }
}
