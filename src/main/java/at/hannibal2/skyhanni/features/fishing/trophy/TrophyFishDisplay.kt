package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.fishing.TrophyFishCaughtEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.SkyBlockUtils

@SkyHanniModule
object TrophyFishDisplay : TrophyCollectionDisplay<TrophyFish>() {
    override val config get() = SkyHanniMod.feature.fishing.trophyFishing.display
    override val trophies get() = TrophyFish.entries
    override val data get() = TrophyFishManager.caughtTrophyFish
    override val header = "§e§lTrophy Fish Display"
    override val posLabel = "Trophy Fishing Display"
    override val collectionName = "Trophy Fishes"
    override val dataSourceName = "Odger"

    override fun hoverInfo(trophy: TrophyFish) = TrophyFishApi.hoverInfo(trophy)
    override fun isOnIsland() = IslandType.CRIMSON_ISLE.isInIsland() || SkyBlockUtils.isStrandedProfile
    override fun holdingRod() = FishingApi.holdingLavaRod
    override fun passesGearCheck() = FishingApi.isTrophyFishing()
    override fun canRenderExtra() = !FishingApi.hasTreasureHook
    override fun beforeUpdate() {
        TrophyFishManager.loadMissingTrophyFish()
    }

    @HandleEvent(onlyOnIsland = CRIMSON_ISLE)
    private fun onIslandJoin() {
        delayedIslandJoinUpdate()
    }

    @HandleEvent
    private fun onTrophyFishCaught(event: TrophyFishCaughtEvent<*>) {
        onCaught(event.virtual.entry, event.rarity)
    }

    @HandleEvent
    private fun onProfileJoin() {
        resetAndUpdate()
    }

    @HandleEvent
    private fun onConfigLoad() {
        watchConfig()
    }

    @HandleEvent
    private fun onGuiRenderTop() {
        render()
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        val base = "fishing.trophyFishing.display"
        event.move(94, "$base.requireHunterArmor", "$base.requireArmor")
    }
}
