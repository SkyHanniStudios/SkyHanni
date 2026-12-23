package at.hannibal2.skyhanni.data.hotx

import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object HotxPatterns {

    private val patternGroup = RepoPattern.group("misc.hotx")

    @RegexTest(
        "New buff: Gain +5% ∮ Sweep.",
        "New buff: Gain +50 ☘ Mangrove Fortune.",
        "New buff: Gain +50 ☘ Fig Fortune.",
        "■ Gain +5% ∮ Sweep.",
        "■ Gain +50 ☘ Mangrove Fortune.",
        "■ Gain +50 ☘ Fig Fortune.",
        "New buff: Gain +50☘ Mining Fortune.",
        "■ Gain +100⸕ Mining Speed.",
        "■ Gain +50☘ Mining Fortune.",
        "■ Gain +15% more Powder while mining.",
        "■ -20% Pickaxe Ability cooldowns.",
        "■ 10x chance to find Golden and",
        "■ Gain 5x Titanium drops.",
        " ■ -20% Pickaxe Ability cooldowns.",
    )
    val rotatingPerkPattern by patternGroup.pattern(
        "perk.generic",
        """ ?(?:New buff: |■ )(?<perk>.*)"""
    )

    // The line that appears before the "current" perk effect in the item tooltip.
    val itemPreEffectPattern by patternGroup.pattern(
        "perk.item.before",
        "Your Current Effect"
    )

    fun Enum<*>.asPatternId(): String = name.lowercase().replace("_", ".")
}
