package at.hannibal2.skyhanni.config.features.inventory.chocolatefactory

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class CFUpgradeWarningsConfig {
    @Expose
    @ConfigOption(
        name = "Upgrade Warning",
        desc = "Chat notification when you have a chocolate factory upgrade available to purchase."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val upgradeWarning: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(
        name = "Upgrade Warning Sound",
        desc = "Also play a sound when an upgrade is available.\n" +
            "§eUpgrade warning must be turned on."
    )
    @ConfigEditorBoolean
    var upgradeWarningSound: Boolean = false

    @Expose
    @ConfigOption(
        name = "Upgrade Warning Interval",
        desc = "How often the upgrade-available warning is repeated in minutes."
    )
    @ConfigEditorSlider(minValue = 0f, maxValue = 10f, minStep = 0.25f)
    val timeBetweenWarnings: Property<Float> = Property.of(1f)

    @Expose
    @ConfigOption(
        name = "Include Time Tower",
        desc = "Include Time Tower in the list of upgrades to be considered 'next best'."
    )
    @ConfigEditorBoolean
    val upgradeWarningTimeTower: Property<Boolean> = Property.of(false)
}
