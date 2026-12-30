package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.data.CrimsonIsleReputationApi
import at.hannibal2.skyhanni.features.nether.reputationhelper.FactionType

/**
 * The world state that picks which variant of a skin is shown.
 */
enum class SkinVariantAxis(private val variant: () -> String) {
    SEASONAL({ (SkyblockSeason.currentSeason ?: SkyblockSeason.SPRING).name }),
    DAY_NIGHT({ if (SkyBlockTime.isDay()) "DAY" else "NIGHT" }),
    CI_FACTION({ (CrimsonIsleReputationApi.factionType ?: FactionType.BARBARIAN).name }),
    ;

    fun keyFor(skinId: String): String = "${skinId}_${variant()}"
}
