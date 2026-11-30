package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.dungeon.DungeonStartEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.HypixelCommands

@SkyHanniModule
object DungeonTrinityHelper {
    private val config get() = SkyHanniMod.feature.dungeon.trinityHelper

    @HandleEvent
    private fun onDungeonStart(event: DungeonStartEvent) {
        if (!config.enabled) return

        TabWidget.DUNGEON_PUZZLE.matchMatcherFirstLine {
            // https://hypixel.net/threads/best-way-to-get-trinitys-number-instead-of-acquiring-actual-friends.5489159/
            val amount = group("amount")?.toIntOrNull() ?: return@matchMatcherFirstLine
            if (amount < 5) return@matchMatcherFirstLine

            TitleManager.sendTitle("§dPossible Trinity")
            val msg = "5 puzzle dungeon, watch out for possible Trinity room!"
            if (config.sendPartyChat) {
                HypixelCommands.partyChat("[SkyHanni] $msg")
            } else {
                ChatUtils.chat(msg)
            }
        }
    }
}
