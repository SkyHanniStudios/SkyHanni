package at.hannibal2.skyhanni.config.features.event.waypoints

import at.hannibal2.skyhanni.config.FeatureToggle
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class ChristmasPresentConfig {
    @Expose
    @ConfigOption(name = "Present Waypoints", desc = "Show all Present waypoints.")
    @ConfigEditorBoolean
    @FeatureToggle
    val allWaypoints: Property<Boolean> = Property.of(false)

    // TODO confirm if this toggle actually does anything, ar there helper waypoints at all?
    @Expose
    @ConfigOption(name = "Entrance Waypoints", desc = "Show helper waypoints.")
    @ConfigEditorBoolean
    val allEntranceWaypoints: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Only Closest", desc = "Only show the closest waypoint.")
    @ConfigEditorBoolean
    var onlyClosest: Boolean = false
}
