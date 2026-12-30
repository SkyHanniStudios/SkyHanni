package at.hannibal2.skyhanni.config.features.foraging

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.annotations.SearchTag

class TreesConfig {

    @Expose
    @ConfigOption(name = "Clean Tree View", desc = "")
    @Accordion
    @SearchTag("fig mangrove helix")
    val cleanView = CleanTreeViewConfig()

    @Expose
    @ConfigOption(name = "Tree Progress Display", desc = "")
    @Accordion
    val progress = TreeProgressConfig()

    @Expose
    @ConfigOption(name = "Compact Sweep Details", desc = "")
    @Accordion
    val compactSweep = CompactSweepDetailsConfig()

    @Expose
    @ConfigOption(name = "Mute Tree Breaking", desc = "Mutes the sound of the tree fully breaking.")
    @ConfigEditorBoolean
    @FeatureToggle
    var muteBreaking = true

    @Expose
    @ConfigOption(name = "Also on Galatea", desc = "Also mute tree breaking sounds on Galatea.")
    @SearchTag("fig mangrove helix")
    @ConfigEditorBoolean
    var muteBreakingOnGalatea = false

}
