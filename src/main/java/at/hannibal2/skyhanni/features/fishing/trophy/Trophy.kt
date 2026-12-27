package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.StringUtils.splitLines

interface Trophy {
    val displayName: String
    val rarity: LorenzRarity
    val coloredName: String
    val internalNames: Map<TrophyRarity, NeuInternalName>
    val description: String?
    val rate: Int? get() = null

    fun hoverInfo(counts: Map<TrophyRarity, Int>): String {
        val bestRarity = counts.filterValues { it > 0 }.keys.maxOrNull() ?: TrophyRarity.BRONZE
        val rateString = rate?.let { " §8[§7$it%§8]" }.orEmpty()
        return buildList {
            add("$coloredName$rateString")
            description?.let { add(it.splitLines(150)) }
            add("")
            TrophyRarity.entries.reversed().mapTo(this) { "${it.formattedString}: ${formatCount(counts[it] ?: 0)}" }
            add("")
            add("§7Total: ${bestRarity.formatCode}${counts.values.sum().addSeparators()}")
        }.joinToString("\n")
    }

    private fun formatCount(count: Int): String = if (count > 0) "§6${count.addSeparators()}" else "§c✖"
}
