package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.SackApi
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat

@SkyHanniModule
object TrophyFishFillet {

    private val MAGMA_FISH = "MAGMA_FISH".toInternalName()
    private val config get() = SkyHanniMod.feature.fishing.trophyFishing

    @HandleEvent(onlyOnSkyblock = true)
    private fun onToolTip(event: ToolTipTextEvent) {
        if (!config.filletTooltip || SackApi.inventory.isInside()) return
        val itemInternalName = event.itemStack.getInternalNameOrNull()?.takeIf {
            it.isTrophyFish()
        } ?: return
        val (fish, rarity) = TrophyFish.getByInternalNameOrNull(itemInternalName) ?: return
        val baseFilletValue = fish.getFilletPer(rarity)

        val multiplier = if (InputKeys.KEY_LSHIFT.isKeyHeld()) event.itemStack.count else 1
        val filletPrice = multiplier * baseFilletValue * MAGMA_FISH.getPrice()

        event.toolTip.add("§7Fillet: §8${baseFilletValue.addSeparators()} Magmafish §7(§6${filletPrice.shortFormat()}§7)")
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "fishing.trophyFilletTooltip", "fishing.trophyFishing.filletTooltip")
    }
}
