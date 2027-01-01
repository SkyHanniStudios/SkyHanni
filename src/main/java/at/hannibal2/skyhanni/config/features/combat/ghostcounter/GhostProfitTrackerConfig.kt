package at.hannibal2.skyhanni.config.features.combat.ghostcounter

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.misc.tracker.individual.IndividualItemTrackerConfig
import at.hannibal2.skyhanni.features.combat.ghosttracker.GhostTracker.GhostTrackerLines
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class GhostProfitTrackerConfig {
    @Expose
    @ConfigOption(name = "Enabled", desc = "Enables the Ghost Profit Tracker.")
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(name = "Display Text", desc = "Drag text to change the appearance of the overlay.")
    @ConfigEditorDraggableList
    val ghostTrackerText: MutableList<GhostTrackerLines> = mutableListOf(
        GhostTrackerLines.KILLS,
        GhostTrackerLines.GHOSTS_SINCE_SORROW,
        GhostTrackerLines.MAX_KILL_COMBO,
        GhostTrackerLines.COMBAT_XP_GAINED,
        GhostTrackerLines.AVERAGE_MAGIC_FIND,
        GhostTrackerLines.BESTIARY_KILLS
    )

    @ConfigOption(
        name = "Max Bestiary",
        desc = "§rThis feature will currently not work properly when having max Ghost Bestiary."
    )
    @ConfigEditorInfoText(infoTitle = "Warning")
    val useless: String? = null

    @Expose
    @ConfigOption(
        name = "Tracker Settings",
        desc = ""
    )
    @Accordion
    val perTrackerConfig: IndividualItemTrackerConfig = IndividualItemTrackerConfig()

    @Expose
    @ConfigLink(owner = GhostProfitTrackerConfig::class, field = "enabled")
    val position: Position = Position(50, 50)
}
