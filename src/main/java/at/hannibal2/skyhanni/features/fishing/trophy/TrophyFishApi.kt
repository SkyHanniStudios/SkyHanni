package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.StringUtils.splitLines

object TrophyFishApi {

    fun hoverInfo(fish: TrophyFish): String? {
        val description = fish.description ?: return null
        val counts = TrophyFishManager.caughtTrophyFish?.get(fish).orEmpty()
        val bestRarity = counts.filterValues { it > 0 }.keys.maxOrNull() ?: TrophyRarity.BRONZE
        val rateString = fish.rate?.let { " §8[§7$it%§8]" }.orEmpty()
        return buildList {
            add("${fish.coloredName}$rateString")
            add(description.splitLines(150))
            add("")
            TrophyRarity.entries.reversed().mapTo(this) { "${it.formattedString}: ${formatCount(counts[it] ?: 0)}" }
            add("")
            add("§7Total: ${bestRarity.formatCode}${counts.values.sum().addSeparators()}")
        }.joinToString("\n")
    }

    private fun formatCount(count: Int): String = if (count > 0) "§6${count.addSeparators()}" else "§c✖"
}
