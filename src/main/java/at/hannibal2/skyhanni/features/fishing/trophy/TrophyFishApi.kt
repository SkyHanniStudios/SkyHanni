package at.hannibal2.skyhanni.features.fishing.trophy

object TrophyFishApi {

    fun hoverInfo(fish: TrophyFish): String? {
        fish.description ?: return null
        return fish.hoverInfo(TrophyFishManager.caughtTrophyFish?.get(fish).orEmpty())
    }
}
