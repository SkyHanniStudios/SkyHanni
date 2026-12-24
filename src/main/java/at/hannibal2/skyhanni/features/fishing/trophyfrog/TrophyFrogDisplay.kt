package at.hannibal2.skyhanni.features.fishing.trophyfrog

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.fishing.TrophyFrogCaughtEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyCollectionDisplay
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NeuInternalName

@SkyHanniModule
object TrophyFrogDisplay : TrophyCollectionDisplay<NeuInternalName>() {
    override val config get() = SkyHanniMod.feature.fishing.trophyFrogs.display
    override val data get() = TrophyFrogManager.frog
    override val header = "§e§lTrophy Frog Display"
    override val posLabel = "Trophy Frog Display"
    override val collectionName = "Trophy Frogs"
    override val dataSourceName = "Researcher Ribery"

    override fun getInternalName(key: NeuInternalName) = key
    override fun getDisplayName(key: NeuInternalName) = TrophyFrogManager.getDisplayName(key)
    override fun hoverInfo(key: NeuInternalName) = TrophyFrogApi.hoverInfo(key)
    override fun isOnIsland() = IslandType.LOTUS_ATOLL.isInIsland()
    override fun holdingRod() = FishingApi.holdingWaterRod
    override fun passesGearCheck() = FishingApi.isWearingAnyTrophyArmor()

    @HandleEvent(onlyOnIsland = LOTUS_ATOLL)
    private fun onIslandJoin() {
        delayedIslandJoinUpdate()
    }

    @HandleEvent
    private fun onTrophyFrogCaught(event: TrophyFrogCaughtEvent) {
        onCaught(event.internalName, event.rarity)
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
}
