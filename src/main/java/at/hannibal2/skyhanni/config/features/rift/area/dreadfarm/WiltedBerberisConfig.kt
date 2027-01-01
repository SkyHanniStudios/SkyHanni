package at.hannibal2.skyhanni.config.features.rift.area.dreadfarm

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class WiltedBerberisConfig {
    @Expose
    @ConfigOption(name = "Enabled", desc = "Show Wilted Berberis helper.")
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "Only on Farmland", desc = "Only show the helper while standing on Farmland blocks.")
    @ConfigEditorBoolean
    var onlyOnFarmland: Boolean = false

    @Expose
    @ConfigOption(name = "Hide Particles", desc = "Hide the Wilted Berberis particles.")
    @ConfigEditorBoolean
    var hideParticles: Boolean = false

    @Expose
    @ConfigOption(
        name = "Mute Others Sounds",
        desc = "Mute nearby Wilted Berberis sounds while not holding a Wand of Farming or not standing on Farmland blocks."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    var muteOthersSounds: Boolean = true

    @Expose
    @ConfigOption(
        name = "Respawn Sequence",
        desc = "Track and show the Wilted Berberis respawn sequence to farm efficiently.",
    )
    @ConfigEditorBoolean
    val respawnSequence: Property<Boolean> = Property.of(true)
}
