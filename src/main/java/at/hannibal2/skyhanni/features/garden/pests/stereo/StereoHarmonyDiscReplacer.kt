package at.hannibal2.skyhanni.features.garden.pests.stereo

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.events.render.gui.ReplaceItemEvent
import at.hannibal2.skyhanni.features.garden.pests.PestApi
import at.hannibal2.skyhanni.features.garden.pests.PestType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.addEnchantGlint
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.setLore
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.setCustomItemName

@SkyHanniModule
object StereoHarmonyDiscReplacer {

    private val config get() = PestApi.config.stereoHarmony

    private const val STEREO_SLOT = 4
    private val discSlots = buildList {
        addAll(11..15)
        addAll(20..24)
        addAll(30..32)
    }

    private val replacements: MutableMap<Int, SafeItemStack> = mutableMapOf()

    private fun isEnabled() = config.replaceMenuIcons && PestApi.stereoInventory.isInside()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (!isEnabled()) return

        val items = event.inventoryItemsWithNull
        val activeVinyl = items[STEREO_SLOT]?.getActiveVinyl()
        replacements.clear()
        discSlots.mapNotNull { slot ->
            items[slot]?.createIcon(activeVinyl)?.let { slot to it }
        }.let(replacements::putAll)
    }

    @HandleEvent
    private fun onInventoryClose() = replacements.clear()

    @HandleEvent
    private fun replaceItem(event: ReplaceItemEvent) {
        if (!isEnabled() || !event.hasItem) return
        val replacement = replacements[event.slot] ?: return
        event.replace(replacement.copy())
    }

    private fun SafeItemStack.getActiveVinyl(): VinylType? = PestApi.stereoPlayingPattern.firstMatcher(getLore()) {
        val name = group("vinyl").trim()
        VinylType.entries.find { it.displayName == name }
    }

    private fun SafeItemStack.createIcon(activeVinyl: VinylType?): SafeItemStack? {
        val vinylType = VinylType.getByInternalNameOrNull(getInternalNameOrNull() ?: return null) ?: return null
        val cropType = PestType.getByVinylOrNull(vinylType)?.crop ?: return null
        return cropType.icon.copy().apply {
            if (vinylType == activeVinyl) addEnchantGlint()
            setLore(this@createIcon.getLoreComponent())
            setCustomItemName(this@createIcon.hoverName)
        }
    }
}
