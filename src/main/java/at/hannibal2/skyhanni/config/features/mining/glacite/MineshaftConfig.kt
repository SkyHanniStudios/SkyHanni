package at.hannibal2.skyhanni.config.features.mining.glacite

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import at.hannibal2.skyhanni.utils.ItemPriceSource

class MineshaftConfig {
    @Expose
    @ConfigOption(
        name = "Profit Per Corpse",
        desc = "Show profit/loss in chat after each looted corpse in the Mineshaft. Also includes breakdown information on hover."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var profitPerCorpseLoot: Boolean = true

    @Expose
    @ConfigOption(
        name = "Tracker Settings",
        desc = ""
    )

    @Accordion
    val trackerSettings: TrackerSettingsConfig = TrackerSettingsConfig()

    class TrackerSettingsConfig {
        @Expose
        /* Taken from pest farmin */
        @ConfigOption(
            name = "Change Price Source",
            desc = "Change what price to use: Bazaar (Sell Offer or Buy Order) or NPC."
        )
        
        @ConfigEditorDropdown
        var priceSource: ItemPriceSource = ItemPriceSource.BAZAAR_INSTANT_BUY
    }
}
