package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.events.MouseClickType
import at.hannibal2.skyhanni.features.combat.Deployable
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.find
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.hasGroup
import at.hannibal2.skyhanni.utils.SkinVariantAxis
import at.hannibal2.skyhanni.utils.StringUtils.removeColor

@SkyHanniModule
object SkinRecordType : RecordType {

    const val PET_SKIN = "PET_SKIN"
    const val HELMET_SKIN = "HELMET_SKIN"
    const val DEPLOYABLE_SKIN = "DEPLOYABLE_SKIN"

    private val patternGroup = RecordTypes.patternGroup.group("skin")

    /**
     * REGEX-TEST: PET_SKIN_GOLDEN_DRAGON_BABY
     */
    private val petSkinIdPattern by patternGroup.pattern(
        "id.pet",
        "PET_SKIN_.+",
    )
    /**
     * REGEX-TEST: This skin can be applied to Magma Lord Helmet.
     * REGEX-TEST: This skin can only be applied to Golden Dragon pets.
     */
    private val appliedToPattern by patternGroup.pattern(
        "lore.appliedto",
        "This skin can (?:only )?be applied to (?<targets>[^.]+)\\.",
    )
    /**
     * REGEX-TEST: Radiant Power Orb, Mana Flux Power Orb, Overflux Power Orb, and Plasmaflux Power Orb
     * REGEX-TEST: Diver's Mask and Abyssal Helmet
     */
    private val targetSeparatorPattern by patternGroup.pattern(
        "lore.targetseparator",
        ", and |, | and ",
    )
    /**
     * REGEX-TEST: This skin is swappable between 19 polar bear variants!
     * REGEX-TEST: This skin will allow you to swap between 15 cute animated plushies!
     */
    private val swapCountPattern by patternGroup.pattern(
        "lore.swapcount",
        "(?:swappable|swap) between (?<variants>\\d+)",
    )
    /**
     * REGEX-TEST: Right-click to preview!
     */
    private val previewHintPattern by patternGroup.pattern(
        "lore.previewhint",
        "(?:(?<right>Right-click)|(?<left>Left-click)|(?<any>Click)) to preview!",
    )
    private val dayNightPattern by patternGroup.pattern("lore.daynight", "adapts to the day-night cycle")
    private val ciFactionPattern by patternGroup.pattern("lore.cifaction", "adapts to your Crimson Isle Faction")
    private val seasonalPattern by patternGroup.pattern("lore.seasonal", "changes based on the current SkyBlock season")
    private val animatedPattern by patternGroup.pattern("lore.animated", "\\banimated\\b")
    private val selectedPattern by patternGroup.pattern("lore.selected", "Selected!$")

    override val name = "SKIN"

    fun isPreviewClick(item: RecordedItem, click: MouseClickType): Boolean = previewHintPattern.findMatcher(item.cleanLore) {
        when {
            hasGroup("right") -> click.isRightClick()
            hasGroup("left") -> click.isLeftClick()
            else -> click != MouseClickType.OTHER
        }
    } ?: false

    fun isPreviewable(item: RecordedItem): Boolean = previewHintPattern.find(item.cleanLore)

    fun isSelectedEntry(item: RecordedItem): Boolean = item.internalName == null && selectedPattern.find(item.cleanLore)

    fun isVariantEntry(item: RecordedItem): Boolean =
        item.internalName == null && !item.filler && (isSelectedEntry(item) || isPreviewable(item))

    private fun isDeployable(target: String): Boolean = Deployable.entries.any { target.startsWith(it.displayName.removeColor()) }

    private fun groupOf(item: RecordedItem): String? {
        if (petSkinIdPattern.find(item.internalName)) return PET_SKIN
        val targets = appliedToPattern.findMatcher(item.cleanLore) { group("targets") } ?: return null
        return if (targetSeparatorPattern.split(targets).any(::isDeployable)) DEPLOYABLE_SKIN else HELMET_SKIN
    }

    private fun axisOf(lore: String): SkinVariantAxis? = when {
        dayNightPattern.find(lore) -> SkinVariantAxis.DAY_NIGHT
        ciFactionPattern.find(lore) -> SkinVariantAxis.CI_FACTION
        seasonalPattern.find(lore) -> SkinVariantAxis.SEASONAL
        else -> null
    }

    override fun classify(item: RecordedItem): Classification? {
        val group = groupOf(item) ?: return null
        val lore = item.cleanLore
        val variants = swapCountPattern.findMatcher(lore) { group("variants").toInt() }
        if (variants != null) return Classification(this, group, selectable = true, variantCount = variants)
        val axis = axisOf(lore)
        if (axis == null && !animatedPattern.find(lore)) return null
        return Classification(this, group, axis, variantCount = axis?.variants?.size ?: 1)
    }
}
