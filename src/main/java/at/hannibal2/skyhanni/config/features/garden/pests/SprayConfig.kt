package at.hannibal2.skyhanni.config.features.garden.pests

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class SprayConfig {

    @Expose
    @ConfigOption(name = "Draw Plot Border", desc = "Draw plots border when holding the Sprayonator.")
    @ConfigEditorBoolean
    @FeatureToggle
    var drawPlotsBorderWhenInHands: Boolean = true

    @Expose
    @ConfigOption(name = "Spray Display", desc = "Show the active spray and duration for your current plot.")
    @ConfigEditorBoolean
    @FeatureToggle
    var displayEnabled: Boolean = true

    @Expose
    @ConfigOption(name = "Show If Not Sprayed", desc = "Also show if current plot is not sprayed.")
    @ConfigEditorBoolean
    @FeatureToggle
    var showNotSprayed: Boolean = false

    @Expose
    @ConfigOption(
        name = "Spray Expiration Notice",
        desc = "Show a notification in chat when a spray runs out in any plot. Only active in Garden.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val expiryNotification: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "New Spray Notice", desc = "Send a message in chat if a new spray is detected when entering a plot.")
    @ConfigEditorBoolean
    @FeatureToggle
    var newSprayNotification: Boolean = false

    @Expose
    @ConfigLink(owner = SprayConfig::class, field = "displayEnabled")
    val displayPosition: Position = Position(390, 75)
}
