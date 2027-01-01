package at.hannibal2.skyhanni.config.features.event.waypoints

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class EasterEggConfig {

    @Expose
    @ConfigOption(
        name = "Egg Waypoints",
        desc = "Show all Easter Egg waypoints.\n" +
            "§eCoordinates may not always be up to date!§r\n" +
            "Last updated: 2026",
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val allWaypoints: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(
        name = "Entrance Waypoints",
        desc = "Not needed for current years Easter Eggs",
    )
    @ConfigEditorBoolean
    val allEntranceWaypoints: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Only Closest", desc = "Only show the closest waypoint.")
    @ConfigEditorBoolean
    val onlyClosest: Property<Boolean> = Property.of(true)
}
