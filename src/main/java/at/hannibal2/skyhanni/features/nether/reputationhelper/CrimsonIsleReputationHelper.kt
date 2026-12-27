package at.hannibal2.skyhanni.features.nether.reputationhelper

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.crimsonisle.ReputationHelperConfig.ShowLocationEntry
import at.hannibal2.skyhanni.data.CrimsonIsleReputationApi
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.repo.CrimsonIsleReputationJson
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.ProfileDataReadyEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.features.nether.reputationhelper.dailyquest.DailyQuestHelper
import at.hannibal2.skyhanni.features.nether.reputationhelper.dailyquest.QuestLoader
import at.hannibal2.skyhanni.features.nether.reputationhelper.kuudra.DailyKuudraBossHelper
import at.hannibal2.skyhanni.features.nether.reputationhelper.miniboss.DailyMiniBossHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.afterChange
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.gui.screens.inventory.InventoryScreen

@SkyHanniModule
object CrimsonIsleReputationHelper {

    private val config get() = SkyHanniMod.feature.crimsonIsle.reputationHelper

    private var display = emptyList<Renderable>()
    private var dirty = true
    var tabListQuestsMissing = false

    /**
     * WRAPPED-REGEX-TEST: " ✖ Rescue Mission"
     * WRAPPED-REGEX-TEST: " ✔ Digested Mushrooms x20"
     * WRAPPED-REGEX-TEST: " ✖ Slugfish x1"
     */
    val tabListQuestPattern by RepoPattern.pattern(
        "crimson.reputationhelper.tablist.quest-no-color",
        "\\s*(?<status>[✖✔]) (?<name>.+?)(?: x(?<amount>\\d+))?$",
    )

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<CrimsonIsleReputationJson>("CrimsonIsleReputation")
        DailyMiniBossHelper.processRepoData(data.MINIBOSS)
        DailyKuudraBossHelper.processRepoData(data.KUUDRA)

        QuestLoader.quests.clear()
        QuestLoader.loadQuests(data.FISHING, "FISHING")
        QuestLoader.loadQuests(data.RESCUE, "RESCUE")
        QuestLoader.loadQuests(data.FETCH, "FETCH")
        QuestLoader.loadQuests(data.DOJO, "DOJO")

        update()
    }

    @HandleEvent
    fun onProfileDataReady(event: ProfileDataReadyEvent) {
        ProfileStorageData.profileSpecific?.crimsonIsle?.let {
            DailyMiniBossHelper.loadData(it)
            DailyKuudraBossHelper.loadData(it)
            DailyQuestHelper.load(it)
        }
    }

    @HandleEvent
    fun onConfigLoad(event: ConfigLoadEvent) {
        config.hideComplete.afterChange {
            updateRender()
        }
    }

    @HandleEvent
    fun onSackChange(event: SackChangeEvent) {
        dirty = true
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    private fun onTick() {
        if (!config.enabled.get()) return
        if (!dirty && display.isEmpty()) {
            dirty = true
        }
        if (dirty) {
            dirty = false
            updateRender()
        }
    }

    private fun updateRender() {
        display = buildList {
            addString("§e§lReputation Helper")
            if (CrimsonIsleReputationApi.factionType == null) {
                addString("§cFaction not found!")
                return
            }

            if (tabListQuestsMissing) {
                addString("§cFaction Quests Widget not found!")
                addString("§7Open §e/tab §7and enable it!")
            } else {
                DailyQuestHelper.run {
                    addQuests()
                }
                DailyMiniBossHelper.run {
                    addDailyMiniBoss()
                }
                DailyKuudraBossHelper.run {
                    addKuudraBoss()
                }
            }
        }
    }

    @HandleEvent(priority = HandleEvent.LOWEST, onlyOnIsland = IslandType.CRIMSON_ISLE)
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!config.enabled.get()) return

        if (config.useHotkey && !isHotkeyHeld()) {
            return
        }

        config.position.renderRenderables(
            display,
            posLabel = "Crimson Isle Reputation Helper",
        )
    }

    fun isHotkeyHeld(): Boolean {
        val isAllowedGui = MinecraftCompat.screen.let {
            it == null || it is InventoryScreen
        }
        if (!isAllowedGui) return false

        return config.hotkey.isKeyHeld()
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "misc.crimsonIsleReputationHelper", "crimsonIsle.reputationHelper.enabled")
        event.move(2, "misc.reputationHelperUseHotkey", "crimsonIsle.reputationHelper.useHotkey")
        event.move(2, "misc.reputationHelperHotkey", "crimsonIsle.reputationHelper.hotkey")
        event.move(2, "misc.crimsonIsleReputationHelperPos", "crimsonIsle.reputationHelper.position")
        event.move(2, "misc.crimsonIsleReputationShowLocation", "crimsonIsle.reputationHelper.showLocation")
    }

    fun update() {
        ProfileStorageData.profileSpecific?.crimsonIsle?.let {
            DailyQuestHelper.saveConfig(it)
            DailyMiniBossHelper.saveConfig(it)
            DailyKuudraBossHelper.saveConfig(it)
        }

        dirty = true
    }

    fun reset() {
        ChatUtils.chat("Reset Reputation Helper.")

        DailyQuestHelper.reset()
        DailyMiniBossHelper.reset()
        DailyKuudraBossHelper.reset()
        update()
    }

    fun readLocationData(locations: List<Double>): LorenzVec? {
        if (locations.isEmpty()) return null
        val [x, y, z] = locations
        return LorenzVec(x, y, z).add(-1, 0, -1)
    }

    fun showLocations() = when (config.showLocation) {
        ShowLocationEntry.ALWAYS -> true
        ShowLocationEntry.ONLY_HOTKEY -> isHotkeyHeld()
        else -> false
    }
}
