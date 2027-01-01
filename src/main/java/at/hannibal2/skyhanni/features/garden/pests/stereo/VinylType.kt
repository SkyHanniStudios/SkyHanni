package at.hannibal2.skyhanni.features.garden.pests.stereo

import at.hannibal2.skyhanni.features.garden.pests.PestApi
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.SafeItemStack

enum class VinylType(val displayName: String, internalNameOverride: String? = null) {
    PRETTY_FLY("Pretty Fly"),
    CRICKET_CHOIR("Cricket Choir"),
    CICADA_SYMPHONY("Cicada Symphony"),
    RODENT_REVOLUTION("Rodent Revolution"),
    BUZZIN_BEATS("Buzzin' Beats"),
    EARTHWORM_ENSEMBLE("Earthworm Ensemble"),
    DYNAMITES("DynaMITES"),
    WINGS_OF_HARMONY("Wings of Harmony"),
    SLOW_AND_GROOVY("Slow and Groovy"),
    NOT_JUST_A_PEST("Not Just a Pest", "VINYL_BEETLE"),
    FIREFLY_IN_THE_HOLE("Firefly in the Hole", "VINYL_FIREFLY"),
    IMAGINE_DRAGONFLIES("Imagine Dragonflies"),
    PRAY_FOR_ME("Pray For Me"),
    NONE("None"),
    ;

    val internalName: NeuInternalName =
        (internalNameOverride ?: "VINYL_$name").toInternalName()

    companion object {
        fun getByName(name: String): VinylType =
            VinylType.entries.find { it.displayName == name } ?: error("Unknown vinyl: '$name'")

        fun getByInternalNameOrNull(internalName: NeuInternalName): VinylType? =
            VinylType.entries.find { it.internalName == internalName }

        fun SafeItemStack.getActiveVinylOrNull(): VinylType? = PestApi.stereoPlayingPattern.firstMatcher(getCleanLore()) {
            val name = group("vinyl").trim()
            VinylType.entries.find { it.displayName == name }
        }
    }
}
