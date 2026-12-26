package at.hannibal2.skyhanni.config.features.inventory

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class AccessoryBagConfig {
    @Expose
    @ConfigOption(
        name = "Show Missing Accessories",
        desc = "Replaces gray dye accessory placeholders in the Accessory Bag with their actual items.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var accessoryBagShowMissing: Boolean = false

    @Expose
    @ConfigOption(
        name = "Missing Accessory Search",
        desc = "Right-click a missing accessory to search for it on the Auction House.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var accessoryBagAhLookup: Boolean = false
}
