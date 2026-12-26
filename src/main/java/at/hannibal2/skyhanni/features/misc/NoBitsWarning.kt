package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.BitsUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.createSound
import at.hannibal2.skyhanni.utils.compat.appendWithColor
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import net.minecraft.ChatFormatting
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object NoBitsWarning {
    private val config get() = SkyHanniMod.feature.misc.bits

    @HandleEvent
    private fun onBitsGain(event: BitsUpdateEvent.BitsGain) {
        if (config.enableWarning && event.bitsAvailable == 0) {
            ChatUtils.clickableChat(
                "§bNo Bits Available! §eClick to buy booster cookies on the bazaar.",
                onClick = { HypixelCommands.bazaar("booster cookie") },
                hover = "§eClick to run /bz booster cookie!",
            )
            // TODO use reminder utils
            TitleManager.sendTitle("§bNo Bits Available")
            val sound = createSound("block.note_block.pling", 0.6f, isWarning = true)
            if (config.notificationSound) SoundUtils.repeatSound(100.milliseconds, 10, sound)
        }

        if (config.bitsGainChatMessage) {
            if (event.bits < config.messageThreshold) return
            ChatUtils.chat(
                componentBuilder {
                    append("You have gained ")
                    appendWithColor(event.difference.addSeparators(), ChatFormatting.AQUA)
                    append(" Bits.")
                }
            )
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(35, "misc.noBitsWarning", "misc.noBitsWarning.enabled")
        event.move(40, "misc.noBitsWarning.enabled", "misc.bits.enableWarning")
        event.move(40, "misc.noBitsWarning.notificationSound", "misc.bits.notificationSound")
        event.move(94, "misc.bits.threshold", "misc.bits.messageThreshold")
    }
}
