package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.events.minecraft.add
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.indexOfFirstOrNull
import java.util.regex.Pattern

/**
 * Adds a "Total: X" line (colored by highest rarity obtained) to a trophy item's tooltip inside its
 * NPC menu, which Hypixel omits. Shared by Trophy Fish (Odger) and Trophy Frogs (Researcher Ribery).
 */
abstract class TrophyTotalCaught {

    protected abstract val discoveredPattern: Pattern
    protected abstract val bronzePattern: Pattern

    protected abstract fun isInInventory(): Boolean
    protected abstract fun isEnabled(): Boolean
    protected abstract fun countsFor(cleanName: String): Map<TrophyRarity, Int>?

    protected fun handleToolTip(event: ToolTipTextEvent) {
        if (!isEnabled() || !isInInventory()) return
        if (event.toolTip.none { discoveredPattern.matcher(it.string).find() }) return

        val counts = countsFor(event.itemStack.cleanName) ?: return
        val bronzeLineIndex = event.toolTip.indexOfFirstOrNull { bronzePattern.matcher(it.string).find() } ?: return

        val bestRarity = counts.filterValues { it > 0 }.keys.maxOrNull() ?: TrophyRarity.BRONZE
        event.toolTip.add(bronzeLineIndex + 1, "")
        event.toolTip.add(bronzeLineIndex + 2, "§7Total: ${bestRarity.formatCode}${counts.values.sum().addSeparators()}")
    }
}
