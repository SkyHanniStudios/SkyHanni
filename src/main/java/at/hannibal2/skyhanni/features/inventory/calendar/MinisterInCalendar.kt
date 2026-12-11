package at.hannibal2.skyhanni.features.inventory.calendar

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.CalendarApi
import at.hannibal2.skyhanni.data.ElectionApi
import at.hannibal2.skyhanni.data.ElectionCandidate
import at.hannibal2.skyhanni.events.InventoryOpenEvent
import at.hannibal2.skyhanni.events.render.gui.ReplaceItemEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ItemUtils.setLoreString
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getMinecraftId
import at.hannibal2.skyhanni.utils.StringUtils.removeResets
import at.hannibal2.skyhanni.utils.StringUtils.splitLines
import at.hannibal2.skyhanni.utils.compat.setCustomItemName
import net.minecraft.world.SimpleContainer

@SkyHanniModule
object MinisterInCalendar {

    private const val MINISTER_SLOT = 38
    private var ministerItemStack: SafeItemStack? = null

    private val prefix = listOf(
        "§8(From SkyHanni)",
        "",
        "§8§m--------------------------",
    )
    private val suffix = listOf(
        "§8§m--------------------------",
        "",
        "§7The Minister is who came in 2nd place",
        "§7during the election. They have one",
        "§7of their perks active.",
    )

    @HandleEvent
    private fun onInventoryOpen(event: InventoryOpenEvent) {
        if (!isEnabled()) return
        if (!CalendarApi.inMainCalendar) return
        val minister = ElectionApi.currentMinister ?: return
        val itemStack = getMayorItemStack(minister)

        val ministerColor = ElectionApi.mayorNameToColorCode(minister.mayorName)

        DelayedRun.runOrNextTick {
            ministerItemStack = changeItem(ministerColor, minister, itemStack)
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        if (!isEnabled()) return
        if (!CalendarApi.inMainCalendar) return
        ministerItemStack = null
    }

    @HandleEvent
    private fun replaceItem(event: ReplaceItemEvent) {
        if (!isEnabled()) return
        if (event.inventory !is SimpleContainer || event.slot != MINISTER_SLOT) return
        if (!CalendarApi.inMainCalendar) return
        event.replace(ministerItemStack ?: return)
    }

    private fun changeItem(
        ministerColor: String,
        minister: ElectionCandidate,
        item: SafeItemStack,
    ): SafeItemStack {
        val ministerDisplayName = "${ministerColor}Minister ${minister.mayorName}"
        val ministerLore = buildList {
            addAll(prefix)
            val activePerks = minister.activePerks
            if (activePerks.isEmpty()) {
                add("§eSomehow this minister has no perks!")
            } else {
                for (perk in activePerks) {
                    add("$ministerColor${perk.perkName}")
                    addAll(perk.description.splitLines(170).removeResets().split("\n").map { "§7$it" })
                }
            }
            addAll(suffix)
        }

        return item.setLoreString(ministerLore).setCustomItemName(ministerDisplayName)
    }

    private fun getMayorItemStack(minister: ElectionCandidate): SafeItemStack {
        var itemStack = "${minister.name}_MAYOR".toInternalName().getItemStack()
        if (itemStack.getMinecraftId().path == "barrier") itemStack = "${minister.name}_MAYOR_MONSTER".toInternalName().getItemStack()
        return itemStack
    }

    private fun isEnabled() = SkyHanniMod.feature.inventory.ministerInCalendar
}
