package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.BossbarUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import net.minecraft.network.protocol.game.ClientboundBossEventPacket

@SkyHanniModule
object BossbarData {

    private var bossbar: String? = null
    private var previousServerBossbar = ""

    fun getBossbar() = bossbar.orEmpty()

    @HandleEvent
    fun onWorldChange() {
        update()
        val oldBossbar = bossbar ?: return
        previousServerBossbar = oldBossbar
        bossbar = null
    }

    @HandleEvent
    private fun onBossbarPacket(event: PacketReceivedEvent) {
        if (event.packet is ClientboundBossEventPacket) DelayedRun.runNextTickEnd(::update)
    }

    private fun update() {
        var multipleBossBars = false
        for (bossBar in MinecraftCompat.hud.bossOverlay.events.values) {
            if (multipleBossBars) {
                return
            }
            multipleBossBars = true
            val bossbarLine = bossBar.name.unformattedTextCompat()
            if (bossbarLine.isBlank() || bossbarLine.isEmpty()) continue
            if (bossbarLine == bossbar) continue
            if (bossbarLine == previousServerBossbar) continue
            if (previousServerBossbar.isNotEmpty()) previousServerBossbar = ""
            bossbar = bossbarLine
            BossbarUpdateEvent(bossbarLine).post()
        }
    }
}
