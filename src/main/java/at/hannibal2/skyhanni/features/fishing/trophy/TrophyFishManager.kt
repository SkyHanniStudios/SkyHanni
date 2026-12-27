package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator.ConfigFixEvent
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelApiTrophyFishTypeData
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.ProfileViewerDataLoadedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.compat.defaultStyleConstructor
import at.hannibal2.skyhanni.utils.compat.setHoverShowText
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.google.gson.JsonObject
import net.minecraft.network.chat.Style

@SkyHanniModule
object TrophyFishManager {

    typealias FishMap = MutableMap<TrophyFish, MutableMap<TrophyRarity, Int>>
    typealias HypixelFishMap = Map<TrophyFish, HypixelApiTrophyFishTypeData>

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing
    private val storage get() = ProfileStorageData.profileSpecific?.crimsonIsle?.trophyFish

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

    val caughtTrophyFish: FishMap?
        get() = storage

    private var loadedPV = false

    fun loadMissingTrophyFish(): Int = caughtTrophyFish?.let { savedStorage ->
        TrophyFish.entries.count {
            savedStorage.putIfAbsent(it, enumMapOf()) == null
        }
    } ?: 0

    @HandleEvent
    private fun onConfigFix(event: ConfigFixEvent) {
        val storageBase = "#profile.crimsonIsle"
        event.move(152, "$storageBase.trophyFishes", "$storageBase.trophyFish")
        event.transform(152, "$storageBase.trophyFish") { element ->
            JsonObject().apply {
                element.asJsonObject.entrySet().forEach { [oldDisplayName, trophyRarityMap] ->
                    val resolvedFish = TrophyFish.getByDisplayNameOrNull(oldDisplayName) ?: run {
                        ErrorManager.crashInDevEnv("Fish not found for \"$oldDisplayName\"")
                        return@forEach
                    }

                    val parsedMap = runCatching {
                        ConfigManager.gson.toJsonTree(trophyRarityMap)
                    }.onFailure { error ->
                        ErrorManager.crashInDevEnv("Could not parse trophy rarity map:\n$error\n\n$trophyRarityMap")
                    }.getOrNull() ?: return@forEach

                    this.add(resolvedFish.name, parsedMap)
                }
            }
        }
    }

    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<TrophyFishJson>("TrophyFish")
        trophyFishInfo = data.trophyFish
        DelayedRun.runOrNextTick {
            loadMissingTrophyFish()
            TrophyFishDisplay.update()
        }
    }

    @HandleEvent
    private fun onProfileViewerDataLoaded(event: ProfileViewerDataLoadedEvent) {
        if (loadedPV || !config.loadFromNeuPV) return
        val savedStorage = caughtTrophyFish ?: return
        val caught = event.getCurrentPlayerData()?.trophyFish?.caught ?: return
        loadedPV = true

        val hasNewData = caught.any { [trophyFish, data] ->
            data.tierCaught.any { [rarity, amount] -> amount > (savedStorage[trophyFish]?.get(rarity) ?: 0) }
        }
        if (!hasNewData) return

        ChatUtils.clickableChat(
            "Click here to load Trophy Fishing data from SkyBlock Profile Viewer!",
            onClick = { updateFromPv(savedStorage, caught) },
            "§eClick to load!",
            oneTimeClick = true,
        )
    }

    private fun updateFromPv(savedStorage: FishMap, caught: HypixelFishMap) {
        for ([trophyFish, data] in caught) {
            val savedCounts = savedStorage.getOrPut(trophyFish, ::enumMapOf)
            for ([rarity, amount] in data.tierCaught) {
                val current = savedCounts[rarity] ?: 0
                if (amount <= current) continue
                savedCounts[rarity] = amount
                ChatUtils.debug("Updated trophy fishing data from SkyBlock Profile Viewer: $trophyFish $rarity: $current -> $amount")
            }
        }
        TrophyFishDisplay.update()
        ChatUtils.chat("Updated Trophy Fishing data via SkyBlock Profile Viewer!")
    }

    // Fetch when talking with Odger
    // Not island-gated because Odger has an Abiphone contact
    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!odgerInventoryNamePattern.matches(event.inventoryName)) return
        val savedStorage = caughtTrophyFish ?: return

        DelayedRun.runOrNextTick {
            val updatedFishes = loadMissingTrophyFish() + event.inventoryItems.values.count { stack ->
                val trophyFish = TrophyFish.getByDisplayNameOrNull(stack.cleanName) ?: return@count false
                val odgerCounts = stack.getCleanLore().mapNotNull { readOdgerLine(it, trophyFish) }.toMap()
                val savedCounts = savedStorage.getOrPut(trophyFish, ::enumMapOf)
                odgerCounts.any { [rarity, amount] -> savedCounts[rarity] != amount }.also {
                    savedCounts.putAll(odgerCounts)
                }
            }
            if (updatedFishes == 0) return@runOrNextTick
            ChatUtils.chat("Updated $updatedFishes Trophy Fishes from Odger.")
            TrophyFishDisplay.update()
        }
    }

    private fun readOdgerLine(line: String, trophyFish: TrophyFish): Pair<TrophyRarity, Int>? {
        val [rawRarity, amount] = odgerRankPattern.matchMatcher(line) {
            group("rarity") to group("amount").formatInt()
        } ?: odgerRankEmptyPattern.matchMatcher(line) {
            group("rarity") to 0
        } ?: return null

        val rarity = TrophyRarity.getByName(rawRarity) ?: ErrorManager.skyHanniError(
            "unknown trophy fish rarity in odger inventory",
            "rawRarity" to rawRarity,
            "line" to line,
            "trophyFish" to trophyFish,
        )
        return rarity to amount
    }

    fun getTooltip(fish: TrophyFish): Style? = TrophyFishApi.hoverInfo(fish)?.let { defaultStyleConstructor.setHoverShowText(it) }
}
