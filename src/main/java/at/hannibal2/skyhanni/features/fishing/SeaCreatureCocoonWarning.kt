package at.hannibal2.skyhanni.features.fishing

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.PartyApi
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.combat.HypixelCocoonChatMessageEvent
import at.hannibal2.skyhanni.features.fishing.seaCreatureXMLGui.SeaCreatureSettings
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.SoundUtils
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object SeaCreatureCocoonWarning {

    private val config get() = SkyHanniMod.feature.fishing.cocoonSettings

    @HandleEvent
    fun onHypixelCocoonMessage(event: HypixelCocoonChatMessageEvent) {
        val name = event.mobName
        if (config.warnWhenCocooned) {
            if (SeaCreatureSettings.getConfig(name)?.shouldWarnWhenCocooned == true) {
                val msg = "§c$name Has Been Cocooned"
                ChatUtils.notifyOrDisable(msg, config::warnWhenCocooned)
                TitleManager.sendTitle(msg)
                SoundUtils.repeatSound(
                    1.milliseconds,
                    repeat = 5,
                    sound = SoundUtils.plingSound,
                )
            }
        }
        if (config.shareInPartyChat) {
            if (SeaCreatureSettings.getConfig(name)?.shouldShareCocoonInChat == true) {
                if (PartyApi.isInParty()) {
                    HypixelCommands.partyChat("My $name has been cocooned!")
                }
            }
        }
    }
}
