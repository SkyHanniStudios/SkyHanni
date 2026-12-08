package at.hannibal2.skyhanni.config.features.garden.visitor

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigEditorKeyMapping
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.features.garden.visitor.VisitorReward
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InputKeys
import com.google.gson.annotations.Expose
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class RewardWarningConfig {
    @Expose
    @ConfigOption(name = "Notify in Chat", desc = "Send a chat message once you talk to a visitor with a reward.")
    @ConfigEditorBoolean
    @FeatureToggle
    var notifyInChat: Boolean = true

    @Expose
    @ConfigOption(name = "Show over Name", desc = "Show the reward name above the visitor name.")
    @ConfigEditorBoolean
    @FeatureToggle
    var showOverName: Boolean = true

    @Expose
    @ConfigOption(name = "Block Refusing Reward", desc = "Prevent refusing visitors with a reward.")
    @ConfigEditorBoolean
    @FeatureToggle
    var preventRefusing: Boolean = true

    @Expose
    @ConfigOption(name = "Bypass Key", desc = "Hold this key to bypass the Prevent Refusing feature.")
    @ConfigEditorKeyMapping(defaultKey = InputConstants.KEY_LCONTROL)
    var bypassKey = InputKeys.KEY_LCONTROL

    @Expose
    @ConfigOption(name = "Items", desc = "Warn for these reward item visitor drops.")
    @ConfigEditorDraggableList
    val drops: MutableList<VisitorReward> = mutableListOf(
        VisitorReward.OVERGROWN_GRASS,
        VisitorReward.GREEN_BANDANA,
        VisitorReward.DEDICATION,
        VisitorReward.MUSIC_RUNE,
        VisitorReward.SPACE_HELMET,
        VisitorReward.CULTIVATING,
        VisitorReward.REPLENISH,
        VisitorReward.COPPER_DYE,
        VisitorReward.FARMING_EXP_BOOST_EPIC,
        VisitorReward.DYE_WILD_STRAWBERRY,
    )

    @Expose
    @ConfigOption(
        name = "Coins per Brass",
        desc = "The price to use for the options below.\n" +
            "Requires at least one of them to be on."
    )
    @ConfigEditorSlider(minValue = 1f, maxValue = 50_000f, minStep = 250f)
    var coinsPerBrassPrice: Int = 6_000

    @Expose
    @ConfigOption(
        name = "Block Refusing Brass",
        desc = "Prevent refusing visitors with a coins per Brass lower than the set value."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var preventRefusingBrass: Boolean = false

    @Expose
    @ConfigOption(
        name = "Block Accepting Brass",
        desc = "Prevent accepting visitors with a coins per Brass higher than the set value."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var preventAcceptingBrass: Boolean = false

    @Expose
    @ConfigOption(
        name = "Acceptable Coin Loss",
        desc = "The price to use for the below options.\n" +
            "Requires one of the below options to be on.\n" +
            "Above options take precedence."
    )
    @ConfigEditorSlider(minValue = 1f, maxValue = 500_000f, minStep = 1_000f)
    var coinsLossThreshold: Int = 150_000

    @Expose
    @ConfigOption(
        name = "Block Refusing Low Loss",
        desc = "Prevent refusing a visitor with a net loss lower than a certain value."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var preventRefusingLowLoss: Boolean = false

    @Expose
    @ConfigOption(
        name = "Block Accepting High Loss",
        desc = "Prevent accepting a visitor with a net loss higher than a certain value."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var preventAcceptingHighLoss: Boolean = false

    @Expose
    @ConfigOption(
        name = "Block Refusing New Visitors",
        desc = "Prevents refusing a visitor you've never completed an offer with.\n" +
            "§eDisabled while on bingo."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var preventRefusingNew: Boolean = true

    @Expose
    @ConfigOption(name = "Transparency", desc = "How transparent the offer buttons should be when blocked.")
    @ConfigEditorSlider(minValue = 0f, maxValue = 255f, minStep = 5f)
    var transparency: Int = 180

    @Expose
    @ConfigOption(name = "Outline", desc = "Add a red/green line around the best offer buttons.")
    @ConfigEditorBoolean
    var optionOutline: Boolean = true

    @SkyHanniModule
    companion object {
        @HandleEvent
        private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
            val base = "garden.visitors.rewardWarning"
            event.move(126, "$base.opacity", "$base.transparency")
            event.move(150, "$base.coinsPerCopperPrice", "$base.coinsPerBrassPrice")
            event.move(150, "$base.preventRefusingCopper", "$base.preventRefusingBrass")
            event.move(150, "$base.preventAcceptingCopper", "$base.preventAcceptingBrass")
        }
    }
}
