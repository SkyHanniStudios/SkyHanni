package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object OdgerTotalCaught {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing

    private val patternGroup = RepoPattern.group("fishing.trophy.odger")

    @RegexTest("Discovered")
    private val discoveredPattern by patternGroup.pattern(
        "discovered.new",
        "Discovered",
    )

    @RegexTest(
        "Bronze ✖",
        "Bronze ✔ (4)",
        "Bronze ✔ (4)",
    )
    private val bronzePattern by patternGroup.pattern(
        "bronze.new",
        "^Bronze.*",
    )

    // Not island-gated because Odger has an Abiphone contact
    @HandleEvent(onlyOnSkyblock = true)
    fun onToolTipEvent(event: ToolTipTextEvent) {
        if (!TrophyFishManager.odgerInventory.isInside()) return
        if (!config.totalFishCaught) return

        if (event.toolTip.none { discoveredPattern.matcher(it.string).find() }) return

        val trophyFishKey = TrophyFishApi.getInternalName(event.itemStack.cleanName)

        val counts = TrophyFishManager.fish?.get(trophyFishKey) ?: return
        val bestFishObtained = counts.filter { it.value > 0 }.keys.maxOrNull() ?: TrophyRarity.BRONZE
        val bronzeLineIndex = event.toolTip.indexOfFirst { bronzePattern.matcher(it.string).find() }

        if (bronzeLineIndex > 0) {
            event.toolTip.add(bronzeLineIndex + 1, "")
            event.toolTip.add(
                bronzeLineIndex + 2,
                "§7Total: ${bestFishObtained.formatCode}${counts.values.sum().addSeparators()}",
            )
        }
    }
}
