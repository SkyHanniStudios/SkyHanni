package at.hannibal2.skyhanni.config.features.fishing

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class ExplodingLilyPadHitboxConfig {
    @Expose
    @ConfigOption(name = "Enabled", desc = "Show Exploding Lily Pad outlines")
    @ConfigEditorBoolean
    @FeatureToggle
    var enabled: Boolean = false

    @Expose
    @ConfigOption(name = "Color", desc = "Color of the hitbox outline")
    @ConfigEditorColour
    var color: ChromaColour = ChromaColour.fromStaticRGB(255, 255, 255, 255)

    @Expose
    @ConfigOption(name = "Line Width", desc = "Width of the hitbox outline")
    @ConfigEditorSlider(minValue = 1f, maxValue = 5f, minStep = 1f)
    var lineWidth: Int = 1
}
