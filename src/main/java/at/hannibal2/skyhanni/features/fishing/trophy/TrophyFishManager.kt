package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.repo.TrophyFishInfo
import at.hannibal2.skyhanni.data.jsonobjects.repo.TrophyFishJson
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.ProfileViewerDataLoadedEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.defaultStyleConstructor
import at.hannibal2.skyhanni.utils.compat.setHoverShowText
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.network.chat.Style

@SkyHanniModule
object TrophyFishManager {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing

    private val patternGroup = RepoPattern.group("fishing.trophyfish")

    /**
     * REGEX-TEST: Gold ✔ (1)
     */
    private val odgerRankPattern by patternGroup.pattern(
        "odger.rank.colorless",
        "(?: +)?(?<rarity>.*) ✔ \\((?<amount>.*)\\)",
    )

    /**
     * REGEX-TEST: Diamond ✖
     */
    private val odgerRankEmptyPattern by patternGroup.pattern(
        "odger.rank.empty.colorless",
        "(?: +)?(?<rarity>.*) ✖",
    )

    /**
     * REGEX-TEST: Trophy Fish
     */
    private val odgerInventoryNamePattern by patternGroup.pattern(
        "odger.inventory",
        "Trophy Fish",
    )

    val odgerInventory = InventoryDetector { odgerInventoryNamePattern }

    fun loadMissingTrophyFish(): Int {
        val savedFishes = fish ?: return 0
        var updatedFishes = 0
        for (internalName in trophyFishInfo.keys) {
            if (savedFishes[internalName] != null) continue
            savedFishes[internalName] = mutableMapOf()
            updatedFishes += 1
        }
        return updatedFishes
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<TrophyFishJson>("TrophyFish")
        trophyFishInfo = data.trophyFish
        // The repo reload runs on a coroutine, the counts map is only changed on the game thread.
        DelayedRun.runOrNextTick {
            loadMissingTrophyFish()
            TrophyFishDisplay.update()
        }
    }

    val fish: MutableMap<String, MutableMap<TrophyRarity, Int>>?
        get() = ProfileStorageData.profileSpecific?.crimsonIsle?.trophyFishes

    private var loadedPV = false

    @HandleEvent
    private fun onProfileViewerDataLoaded(event: ProfileViewerDataLoadedEvent) {
        // The thread of this event is not known, the counts map is only changed on the game thread.
        DelayedRun.runOrNextTick {
            if (loadedPV || !config.loadFromNeuPV) return@runOrNextTick

            val caughtTrophyFish = event.getCurrentPlayerData()?.trophyFish?.caught ?: return@runOrNextTick

            loadedPV = true

            val savedFishes = fish ?: return@runOrNextTick
            var changed = false
            var newFish = 0

            val pvData = mutableListOf<Triple<String, TrophyRarity, Int>>()
            for ([fishName, apiAmount] in caughtTrophyFish) {
                val rarity = TrophyRarity.getByName(fishName) ?: continue
                val name = fishName.split("_").dropLast(1).joinToString("")

                val savedFishData = savedFishes.getOrPut(name) {
                    newFish++
                    mutableMapOf()
                }

                val currentSavedAmount = savedFishData[rarity] ?: 0
                pvData.add(Triple(name, rarity, apiAmount))
                if (apiAmount > currentSavedAmount) {
                    changed = true
                }
            }
            if (changed) {
                val message = "Click here to load Trophy Fishing data from SkyBlock Profile Viewer!"
                val newFishCount = newFish

                ChatUtils.clickableChat(
                    message,
                    onClick = {
                        updateFromPv(savedFishes, pvData, newFishCount)
                    },
                    "§eClick to load!",
                    oneTimeClick = true,
                )
            }
        }
    }

    // Fetch when talking with Odger
    // Not island-gated because Odger has an Abiphone contact
    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (event.inventoryName != "Trophy Fish") return

        // This event can run on the Netty thread, the counts map is only changed on the game thread.
        DelayedRun.runOrNextTick {
            val updates = CountUpdates()
            val newFish = loadMissingTrophyFish()
            updates.addNewFish(newFish)
            var updatedFishes = newFish
            val savedFishes = fish ?: return@runOrNextTick
            for (stack in event.inventoryItems.values) {
                val internalName = TrophyFishApi.getInternalName(stack.cleanName)

                fun getRarity(rawRarity: String, line: String): TrophyRarity =
                    TrophyRarity.getByName(rawRarity) ?: ErrorManager.skyHanniError(
                        "unknown trophy fish rarity in odger inventory",
                        "rawRarity" to rawRarity,
                        "line" to line,
                        "stack.name" to stack.cleanName,
                        "internalName" to internalName,
                    )

                var updated = false
                for (line in stack.getCleanLore()) {
                    val [rarity, amount] = odgerRankPattern.matchMatcher(line) {
                        val rarity = getRarity(group("rarity"), line)
                        val amount = group("amount").formatInt()
                        rarity to amount
                    } ?: odgerRankEmptyPattern.matchMatcher(line) {
                        val rarity = getRarity(group("rarity"), line)
                        rarity to 0
                    } ?: continue

                    val stored = savedFishes[internalName]?.get(rarity)
                    if (amount != stored) {
                        updated = true
                        updates.addChange(internalName, rarity, stored, amount)
                        savedFishes.getOrPut(internalName) { mutableMapOf() }[rarity] = amount
                    }
                }
                if (updated) {
                    updatedFishes++
                }
            }

            if (updatedFishes > 0) {
                updates.send("Updated $updatedFishes Trophy Fishes from Odger.")
                TrophyFishDisplay.update()
            }
        }
    }

    private fun updateFromPv(
        savedFishes: Map<String, MutableMap<TrophyRarity, Int>>,
        pvData: List<Triple<String, TrophyRarity, Int>>,
        newFish: Int,
    ) {
        val updates = CountUpdates()
        updates.addNewFish(newFish)
        for ([name, rarity, newValue] in pvData) {
            val saved = savedFishes[name] ?: continue

            val stored = saved[rarity]
            if (newValue > (stored ?: 0)) {
                saved[rarity] = newValue
                updates.addChange(name, rarity, stored, newValue)
            }
        }
        TrophyFishDisplay.update()
        updates.send("Updated Trophy Fishing data via SkyBlock Profile Viewer!")
    }

    // Collects the count changes of one Odger or profile viewer update for the chat hover and the clipboard.
    private class CountUpdates {

        private class Change(val internalName: String, val rarity: TrophyRarity, val old: Int?, val new: Int) {
            val name get() = getInfo(internalName)?.displayName ?: internalName
        }

        private val changes = mutableListOf<Change>()
        private var newFishCount = 0

        fun addNewFish(count: Int) {
            newFishCount += count
        }

        fun addChange(internalName: String, rarity: TrophyRarity, old: Int?, new: Int) {
            changes.add(Change(internalName, rarity, old, new))
        }

        fun send(message: String) {
            val clipboard = buildList {
                newFishLine()?.let(::add)
                for (change in changes) {
                    val name = change.name.removeColor()
                    val rarity = change.rarity.formattedString.removeColor()
                    val old = change.old?.addSeparators() ?: "none"
                    val new = change.new.addSeparators()
                    add("$name $rarity: $old -> $new")
                }
            }.joinToString("\n")
            ChatUtils.clickableChat(
                message,
                onClick = { ClipboardUtils.copyToClipboardAsync(clipboard) },
                hover = hoverLines().joinToString("\n"),
            )
        }

        private fun newFishLine(): String? = "Found $newFishCount new fish types".takeIf { newFishCount > 0 }

        private fun hoverLines(): List<String> = buildList {
            newFishLine()?.let { add("§7$it") }
            // A missing count becoming 0 says nothing, the clipboard still lists it.
            val shown = changes.filterNot { it.old == null && it.new == 0 }
            val listed = if (shown.size > MAX_HOVER_CHANGES) shown.take(MAX_HOVER_CHANGES - 1) else shown
            for (change in listed) {
                val old = change.old?.let { "§c${it.addSeparators()}" } ?: "§8none"
                add("§f${change.name} ${change.rarity.formattedString}§7: $old §7→ §a${change.new.addSeparators()}")
            }
            if (shown.size > listed.size) add("§7... and ${shown.size - listed.size} more")
            add(" ")
            add("§eClick to copy all changes!")
        }

        private companion object {
            const val MAX_HOVER_CHANGES = 5
        }
    }

    private var trophyFishInfo = emptyMap<String, TrophyFishInfo>()

    fun getInfo(internalName: String): TrophyFishInfo? = trophyFishInfo[internalName]

    fun getInfoByName(name: String) = trophyFishInfo.values.find { it.displayName == name }

    fun TrophyFishInfo.getFilletValue(rarity: TrophyRarity): Int {
        return fillet.getOrDefault(rarity, -1)
    }

    fun getTooltip(internalName: String): Style? {
        val display = TrophyFishApi.hoverInfo(internalName) ?: return null
        return defaultStyleConstructor.setHoverShowText(display)
    }
}
