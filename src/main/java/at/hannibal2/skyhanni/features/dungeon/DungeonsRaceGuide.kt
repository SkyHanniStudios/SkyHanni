package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.DungeonHubRacesJson
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.OwnInventoryItemUpdateEvent
import at.hannibal2.skyhanni.events.OwnInventoryMenuUpdateEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.ParkourHelper
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object DungeonsRaceGuide {

    private val config get() = SkyHanniMod.feature.dungeon.dungeonsRaceGuide

    private val CANCEL_RACE_ITEM = "CANCEL_RACE_ITEM".toInternalName()

    // Hypixel sends the SkyBlock Menu slot as raw slot 44, which is hotbar index 8
    private const val SKYBLOCK_MENU_SLOT = 8

    /**
     * REGEX-TEST: PRECURSOR RUINS RACE 00:05.443            1577/1577✎ Mana
     */
    private val raceActivePattern by RepoPattern.pattern(
        "dungeon.race.active.colorless",
        "(?<race>[\\w ]+) RACE [\\d:.]+",
    )

    private val parkourHelpers: MutableMap<String, ParkourHelper> = mutableMapOf()

    private var inRace: Boolean = false
    private var currentRace: String? = null

    @HandleEvent
    private fun onIslandLeave() {
        reset()
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<DungeonHubRacesJson>("DungeonHubRaces")
        parkourHelpers.clear()
        for ([key, map] in data.data) {
            // Most race settings have no path recorded in the repo yet, only "nothing:no_return" is filled in
            val path = map["nothing:no_return"] ?: continue
            if (path.locations.isEmpty()) continue
            parkourHelpers[key] = ParkourHelper(
                path.locations,
                path.shortCuts,
                platformSize = 1.0,
                detectionRange = 7.0,
                depth = false,
            )
        }
        updateConfig()
    }

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.rainbowColor, config.monochromeColor, config.lookAhead) {
            updateConfig()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.DUNGEON_HUB)
    private fun onOwnInventoryMenuUpdate(event: OwnInventoryMenuUpdateEvent) {
        updateRaceState(event.itemStack.getInternalNameOrNull() == CANCEL_RACE_ITEM)
    }

    // Only a fallback: the menu slot has its own event, but a normal slot sync can arrive first
    @HandleEvent(onlyOnIsland = IslandType.DUNGEON_HUB)
    private fun onOwnInventoryItemUpdate(event: OwnInventoryItemUpdateEvent) {
        if (event.slot != SKYBLOCK_MENU_SLOT) return
        val menuStack = event.itemStack
        updateRaceState(menuStack.getInternalNameOrNull() == CANCEL_RACE_ITEM)
    }

    private fun updateRaceState(nowInRace: Boolean) {
        if (inRace == nowInRace) return
        if (!nowInRace) reset()
    private fun onOwnInventoryItemUpdate() {
        val menuStack = InventoryUtils.getItemsInOwnInventoryWithNull()?.get(8)
        val nowInRace = menuStack?.getInternalNameOrNull() == CANCEL_RACE_ITEM
        if (inRace && !nowInRace) {
            reset()
        }
        inRace = nowInRace
    }

    @HandleEvent(onlyOnIsland = IslandType.DUNGEON_HUB)
    private fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        if (!config.enabled) return
        raceActivePattern.findMatcher(event.actionBar.removeColor()) {
            currentRace = group("race").replace(" ", "_").lowercase()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.DUNGEON_HUB)
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!config.enabled || !inRace) return
        val helper = currentRace?.let { parkourHelpers[it] } ?: return
        helper.render(event)
    }

    private fun updateConfig() {
        parkourHelpers.values.forEach {
            it.rainbowColor = config.rainbowColor.get()
            it.monochromeColor = config.monochromeColor.get()
            it.lookAhead = config.lookAhead.get() + 1
        }
    }

    private fun reset() {
        inRace = false
        currentRace = null
        parkourHelpers.forEach { it.value.reset() }
    }
}
