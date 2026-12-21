package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.data.CrimsonIsleReputationApi
import at.hannibal2.skyhanni.features.nether.reputationhelper.FactionType

/**
 * The world state that picks which variant of a skin is shown. [detected] is null while that state is unknown.
 */
enum class SkinVariantAxis(val variants: List<String>, private val fallback: String, private val detect: () -> String?) {
    SEASONAL(SkyblockSeason.entries.map { it.name }, SkyblockSeason.SPRING.name, { SkyblockSeason.currentSeason?.name }),
    DAY_NIGHT(listOf("DAY", "NIGHT"), "DAY", { if (SkyBlockTime.isDay()) "DAY" else "NIGHT" }),
    CI_FACTION(FactionType.entries.map { it.name }, FactionType.BARBARIAN.name, { CrimsonIsleReputationApi.factionType?.name }),
    ;

    val detected: String? get() = detect()
    val current: String get() = detected ?: fallback

    fun keyFor(skinId: String): String = "${skinId}_$current"
}
