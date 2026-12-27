package at.hannibal2.skyhanni.events.fishing

import at.hannibal2.skyhanni.api.event.EnumTypedSkyHanniEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.features.fishing.trophyfrog.TrophyFrog
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when the player catches a trophy frog.
 * @param frog the [TrophyFrog.Type] of the trophy frog caught.
 * @param rarity The rarity of the caught trophy frog.
 * @see TrophyFrog.Type
 */
@PrimaryFunction("onTrophyFrogCaught")
class TrophyFrogCaughtEvent<F : TrophyFrog.Type>(
    frog: F,
    val rarity: TrophyRarity,
) : EnumTypedSkyHanniEvent<F>(frog)
