package at.hannibal2.skyhanni.config.features.misc.frogmask

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class FrogMaskWarningConfig {

    @Expose
    @ConfigOption(
        name = "Enabled",
        desc = "Displays a warning when foraging/being in a wrong region of the park while wearing a §5Frog Mask§r.",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Cooldown", desc = "Change how much time needs to pass before you get warned again.")
    @ConfigEditorSlider(minValue = 5f, maxValue = 60f, minStep = 1f)
    val cooldown: Property<Int> = Property.of(30)

    @Expose
    @ConfigOption(name = "Warning Type", desc = "Change when you want to be warned.")
    @ConfigEditorDropdown
    val warningType: Property<WarningType> = Property.of(WarningType.FORAGING)

    enum class WarningType(private val displayName: String) {
        NEVER("§cNever"),
        BEING("§eWhile in Park"),
        FORAGING("§aWhile actively foraging"),
        ;

        override fun toString() = displayName
    }
}
