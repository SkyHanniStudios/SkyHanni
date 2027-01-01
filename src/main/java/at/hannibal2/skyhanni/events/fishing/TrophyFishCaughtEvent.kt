package at.hannibal2.skyhanni.events.fishing

import at.hannibal2.skyhanni.api.event.EnumTypedSkyHanniEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFish
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when the player catches a trophy fish.
 * @param rarity The rarity of the caught trophy fish.
 * @param amount How many were caught in this message. More than 1 when several were caught at once.
 */
@PrimaryFunction("onTrophyFishCaught")
class TrophyFishCaughtEvent<F : TrophyFish.Type>(
    fish: F,
    val rarity: TrophyRarity,
    val amount: Int = 1,
) : EnumTypedSkyHanniEvent<F>(fish)
