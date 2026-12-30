package at.hannibal2.skyhanni.config.features.foraging

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

class CompactSweepDetailsConfig {
    @Expose
    @ConfigOption(name = "Compact Sweep Details", desc = "Compacts messages related to Sweep Details calculations.")
    @ConfigEditorBoolean
    @FeatureToggle
    var compactSweepDetails = true

    @Expose
    @ConfigOption(name = "Amount to Retain", desc = "How many of the last Compact Sweep messages to show in chat.")
    @ConfigEditorSlider(minValue = 1f, maxValue = 30f, minStep = 1f)
    var compactSweepAmount = 5
}
