package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.indexOfFirstOrNull
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object OdgerTotalCaught {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing

    private val patternGroup = RepoPattern.group("fishing.trophy.odger")

    /**
     * REGEX-TEST: Discovered
     */
    private val discoveredPattern by patternGroup.pattern(
        "discovered.new",
        "Discovered",
    )

    /**
     * REGEX-TEST: Bronze ✖
     * REGEX-TEST: Bronze ✔ (4)
     * REGEX-TEST: Bronze ✔ (4)
     */
    private val bronzePattern by patternGroup.pattern(
        "bronze.new",
        "^Bronze.*",
    )

    // Not island-gated because Odger has an Abiphone contact
    @HandleEvent(onlyOnSkyblock = true)
    private fun onToolTipEvent(event: ToolTipTextEvent) {
        if (!config.totalFishCaught || !TrophyFishManager.odgerInventory.isInside()) return
        if (event.toolTip.none { discoveredPattern.matcher(it.string).find() }) return

        val resolvedFish = TrophyFish.getByDisplayNameOrNull(event.itemStack.cleanName) ?: return
        val counts = TrophyFishManager.caughtTrophyFish?.get(resolvedFish)?.takeIfNotEmpty() ?: return
        val bronzeLineIndex = event.toolTip.indexOfFirstOrNull { bronzePattern.matcher(it.string).find() } ?: return

        val bestRarity = counts.filterValues { it > 0 }.keys.maxOrNull() ?: TrophyRarity.BRONZE
        event.toolTip.add(bronzeLineIndex + 1, "")
        event.toolTip.add(bronzeLineIndex + 2, "§7Total: ${bestRarity.formatCode}${counts.values.sum().addSeparators()}")
    }
}
