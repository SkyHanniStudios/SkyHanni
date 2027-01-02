package at.hannibal2.skyhanni.config.features.fishing

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorColour
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class ExplodingLilyPadConfig {
    @Expose
    @ConfigOption(name = "Show Size", desc = "Shows Size above Exploding Lily Pads")
    @FeatureToggle
    @ConfigEditorBoolean
    var showSize: Boolean = true

    @Expose
    @ConfigOption(name = "Color", desc = "Set color of Size Display")
    @ConfigEditorColour
    var color: ChromaColour = ChromaColour.fromStaticRGB(255, 255, 85, 255)

    @Expose
    @ConfigOption(name = "Text Scale", desc = "Sets Text scale")
    @ConfigEditorSlider(minValue = 1f, maxValue = 20f, minStep = 1f)
    var textScale: Int = 5

    @Expose
    @ConfigOption(name = "Hitbox Outline", desc = "Hitbox Outline Settings")
    @Accordion
    val hitboxOutline: ExplodingLilyPadHitboxConfig = ExplodingLilyPadHitboxConfig()
}
