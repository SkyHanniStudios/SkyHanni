package at.hannibal2.skyhanni.events.fishing

import at.hannibal2.skyhanni.api.event.EnumTypedSkyHanniEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishType
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when the player catches a trophy fish.
 * @param rarity The rarity of the caught trophy fish.
 */
@PrimaryFunction("onTrophyFishCaught")
class TrophyFishCaughtEvent<F : TrophyFishType>(
    fish: F,
    val rarity: TrophyRarity,
) : EnumTypedSkyHanniEvent<F>(fish)
