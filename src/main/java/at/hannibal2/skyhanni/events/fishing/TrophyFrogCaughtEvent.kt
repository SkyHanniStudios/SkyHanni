package at.hannibal2.skyhanni.events.fishing

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.NeuInternalName

/**
 * Fired when the player catches a trophy frog.
 *
 * @param internalName The bronze NEU item of the caught trophy frog, e.g. COMMON_FROG_BRONZE.
 * @param rarity The rarity of the caught trophy frog.
 */
@PrimaryFunction("onTrophyFrogCaught")
class TrophyFrogCaughtEvent(val internalName: NeuInternalName, val rarity: TrophyRarity) : SkyHanniEvent()
