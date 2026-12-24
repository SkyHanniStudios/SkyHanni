package at.hannibal2.skyhanni.features.rift.everywhere.motes

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.features.rift.RiftApi.motesNpcPrice
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object ShowMotesNpcSellPrice {

    private val config get() = RiftApi.config.motes

    private val burgerPattern by RepoPattern.pattern(
        "rift.everywhere.burger",
        ".*(?:§\\w)+You have (?:§\\w)+(?<amount>\\d) Grubber Stacks.*",
    )

    @HandleEvent
    private fun onToolTip(event: ToolTipTextEvent) {
        if (!isShowPriceEnabled()) return

        val itemStack = event.itemStack

        val baseMotes = itemStack.motesNpcPrice() ?: return
        val burgerStacks = config.burgerStacks
        val burgerText = if (burgerStacks > 0) "(${burgerStacks}x≡) " else ""
        val size = itemStack.count
        if (size > 1) {
            event.toolTip.add(
                "§6NPC price: $burgerText§d${baseMotes.addSeparators()} Motes " +
                    "§7($size x §d${(baseMotes / size).addSeparators()} Motes§7)",
            )
        } else {
            event.toolTip.add("§6NPC price: $burgerText§d${baseMotes.addSeparators()} Motes")
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        burgerPattern.matchMatcher(event.message) {
            config.burgerStacks = group("amount").toInt()
            ChatUtils.chat("Set your McGrubber's burger stacks to ${group("amount")}.")
        }
    }

    private fun isShowPriceEnabled() = RiftApi.inRift() && config.showPrice
}
