package at.hannibal2.skyhanni.features.minion

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.InfernoMinionFuelsJson
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.features.minion.MinionFeatures.MINION_FUEL_SLOT
import at.hannibal2.skyhanni.features.minion.MinionFeatures.MINION_PICKUP_SLOT
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object InfernoMinionFeatures {
    private val config get() = SkyHanniMod.feature.misc.minions

    /**
     * REGEX-TEST: Inferno Minion I
     * REGEX-TEST: Inferno Minion II
     * REGEX-TEST: Inferno Minion IX
     * REGEX-TEST: Inferno Minion VIII
     * REGEX-TEST: Inferno Minion 1
     * REGEX-FAIL: Inferno Minion Recipes
     * REGEX-FAIL: Inferno Minion -> Capsaicin Eyed
     */
    val infernoMinionTitlePattern by RepoPattern.pattern(
        "minion.infernominiontitle",
        "Inferno Minion (?:[IVX]{1,4}|\\d+)$",
    )
    var fuelItemIds = emptySet<NeuInternalName>()
        private set
    val inventory = InventoryDetector { infernoMinionTitlePattern }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<InfernoMinionFuelsJson>("InfernoMinionFuels")
        fuelItemIds = data.minionFuels.toSet()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!config.infernoFuelBlocker) return
        if (!inventory.isInside()) return

        val fuelItemName = event.container.getSlot(MINION_FUEL_SLOT).item.hoverName
        val containsFuel =
            NeuInternalName.fromItemNameOrNull(fuelItemName.formattedTextCompatLeadingWhiteLessResets()) in fuelItemIds
        if (!containsFuel) return

        if (event.slot?.index == MINION_FUEL_SLOT || event.slot?.index == MINION_PICKUP_SLOT) {
            if (KeyboardManager.isModifierKeyDown()) return
            event.cancel()
        }
    }

    @HandleEvent
    private fun onToolTip(event: ToolTipTextEvent) {
        if (!config.infernoFuelBlocker) return
        if (!inventory.isInside()) return
        event.slot?.index ?: return

        val hoverName = event.itemStack.hoverName
        val itemName = hoverName.formattedTextCompatLeadingWhiteLessResets()
        val containsFuel = NeuInternalName.fromItemNameOrNull(itemName) in fuelItemIds
        if (!containsFuel) return

        val toolTip = event.toolTip
        if (event.slot.index == MINION_FUEL_SLOT) {
            toolTip.add("")
            toolTip.add("§c[SkyHanni] is blocking you from taking this out!")
            toolTip.add("  §7(Bypass by holding the ${KeyboardManager.getModifierKeyName()} key)")
        }
        if (event.slot.index == MINION_PICKUP_SLOT) {
            toolTip.add("")
            toolTip.add("§c[SkyHanni] is blocking you from picking this minion up!")
            toolTip.add("  §7(Bypass by holding the ${KeyboardManager.getModifierKeyName()} key)")
        }
    }
}
