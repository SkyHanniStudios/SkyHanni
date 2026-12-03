package at.hannibal2.skyhanni.events.fishing

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFish
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.NeuInternalName

/**
 * Fired when the player catches a trophy fish.
 *
 * @param trophyFishName The internal name of the caught trophy fish.
 * @param rarity The rarity of the caught trophy fish.
 */
@PrimaryFunction("onTrophyFishCaught")
class TrophyFishCaughtEvent(
    val trophyFishName: NeuInternalName,
    val rarity: TrophyRarity,
) : SkyHanniEvent()
