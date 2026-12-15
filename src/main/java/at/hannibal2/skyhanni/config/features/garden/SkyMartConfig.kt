package at.hannibal2.skyhanni.config.features.garden

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.utils.ItemPriceSource
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class SkyMartConfig {
    @Expose
    @ConfigOption(name = "Brass Price", desc = "Show Brass to coin prices inside the SkyMart inventory.")
    @ConfigEditorBoolean
    @FeatureToggle
    var brassPrice: Boolean = false

    @Expose
    @ConfigOption(name = "Item Scale", desc = "Change the size of the items.")
    @ConfigEditorSlider(minValue = 0.3f, maxValue = 5f, minStep = 0.1f)
    var itemScale: Double = 1.0

    // TODO move to an accordion for Brass Price Config, rename to position
    @Expose
    @ConfigLink(owner = SkyMartConfig::class, field = "brassPrice")
    val brassPricePos: Position = Position(211, 132)

    @Expose
    @ConfigOption(
        name = "Change Price Source",
        desc = "Change what price to use: Bazaar (Sell Offer or Buy Order) or NPC."
    )
    @ConfigEditorDropdown
    var priceSource: ItemPriceSource = ItemPriceSource.BAZAAR_INSTANT_SELL
}
