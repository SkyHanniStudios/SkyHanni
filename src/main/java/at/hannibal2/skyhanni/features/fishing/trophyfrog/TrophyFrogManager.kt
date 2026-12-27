package at.hannibal2.skyhanni.features.fishing.trophyfrog

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object TrophyFrogManager {

    typealias FrogMap = MutableMap<TrophyFrog, MutableMap<TrophyRarity, Int>>

    private val storage get() = ProfileStorageData.profileSpecific?.lotusAtoll

    private val patternGroup = RepoPattern.group("fishing.trophyfrog")

    /**
     * REGEX-TEST: Diamond ✔ (2)
     * REGEX-TEST: Bronze ✔ (615)
     */
    private val riberyRankPattern by patternGroup.pattern(
        "ribery.rank.colorless",
        "(?: +)?(?<rarity>.*) ✔ \\((?<amount>.*)\\)",
    )

    /**
     * REGEX-TEST: Diamond ✖
     * REGEX-TEST: Gold ✖
     */
    private val riberyRankEmptyPattern by patternGroup.pattern(
        "ribery.rank.empty.colorless",
        "(?: +)?(?<rarity>.*) ✖",
    )

    /**
     * REGEX-TEST: Trophy Frogs
     */
    private val riberyInventoryNamePattern by patternGroup.pattern(
        "ribery.inventory",
        "Trophy Frogs",
    )

    val riberyInventory = InventoryDetector { riberyInventoryNamePattern }

    /**
     * REGEX-TEST: How to Catch
     */
    private val howToCatchPattern by patternGroup.pattern(
        "ribery.howtocatch",
        "How to Catch",
    )

    val caughtTrophyFrogs: FrogMap?
        get() = storage?.trophyFrog

    val howToCatch: MutableMap<TrophyFrog, String>?
        get() = storage?.trophyFrogHowToCatch

    // Fetch when talking with Researcher Ribery
    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!riberyInventoryNamePattern.matches(event.inventoryName)) return

        val savedStorage = caughtTrophyFrogs ?: return
        val savedHowToCatch = howToCatch ?: return

        val updatedFrogs = event.inventoryItems.values.count { stack ->
            val frog = TrophyFrog.getByDisplayNameOrNull(stack.cleanName) ?: return@count false
            val lore = stack.getCleanLore()
            readDescription(lore)?.let { savedHowToCatch[frog] = it }

            val riberyCounts = lore.mapNotNull { readRiberyLine(it, frog) }.toMap()
            val savedCounts = savedStorage.getOrPut(frog, ::enumMapOf)
            riberyCounts.any { [rarity, amount] -> savedCounts[rarity] != amount }.also {
                savedCounts.putAll(riberyCounts)
            }
        }

        if (updatedFrogs > 0) {
            ChatUtils.chat("Updated $updatedFrogs Trophy Frogs from Researcher Ribery.")
        }
        TrophyFrogDisplay.update()
    }

    private fun readRiberyLine(line: String, frog: TrophyFrog): Pair<TrophyRarity, Int>? {
        val [rawRarity, amount] = riberyRankPattern.matchMatcher(line) {
            group("rarity") to group("amount").formatInt()
        } ?: riberyRankEmptyPattern.matchMatcher(line) {
            group("rarity") to 0
        } ?: return null

        val rarity = TrophyRarity.getByName(rawRarity) ?: ErrorManager.skyHanniError(
            "unknown trophy frog rarity in Ribery inventory",
            "rawRarity" to rawRarity,
            "line" to line,
            "trophyFrog" to frog,
        )
        return rarity to amount
    }

    // Grabs the "How to Catch" description: the lines after that header until the next blank line.
    private fun readDescription(lore: List<String>): String? {
        val start = lore.indexOfFirst { howToCatchPattern.matches(it.trim()) }
        if (start == -1) return null
        val lines = lore.drop(start + 1).takeWhile { it.isNotBlank() }.map { it.trim() }
        return lines.joinToString(" ").ifBlank { null }
    }
}
