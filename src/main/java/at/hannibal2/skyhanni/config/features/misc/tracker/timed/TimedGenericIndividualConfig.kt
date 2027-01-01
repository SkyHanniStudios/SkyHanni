package at.hannibal2.skyhanni.config.features.misc.tracker.timed

import at.hannibal2.skyhanni.config.features.misc.tracker.generic.TimedTrackerConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.individual.GenericIndividualTrackerConfig
import at.hannibal2.skyhanni.config.features.misc.tracker.settings.TrackerSettings
import at.hannibal2.skyhanni.utils.ConfigUtils.jumpToEditor
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.Accordion
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

// Any classes using this will soon be ported, at which point this will be removed. -Dae
@Deprecated("Use `TrackerConfig` instead", replaceWith = ReplaceWith("TrackerConfig"))
open class TimedGenericIndividualConfig<out Type : TrackerSettings>(
    createType: (() -> Type)? = null,
) : GenericIndividualTrackerConfig<Type>(createType) {
    @Expose
    @ConfigOption(name = "Timed Tracker", desc = "Timed Tracker Settings")
    @Accordion
    val timedTracker: TimedTrackerConfig = TimedTrackerConfig()

    @ConfigOption(
        name = "Universal Settings",
        desc = "Click to open the universal tracker settings.",
    )
    @ConfigEditorButton(buttonText = "OPEN")
    val universalTracker: Runnable = Runnable { config::tracker.jumpToEditor() }

    @ConfigOption(
        name = "Sync Settings",
        desc = "Sync these settings with universal tracker settings. \n" +
            "§c§lTHIS WILL OVERRIDE ALL OF YOUR CURRENT TRACKER SETTINGS!",
    )
    @ConfigEditorButton(buttonText = "SYNC")
    val syncButton: Runnable = Runnable { syncSettings() }

    override fun syncSettings() {
        super.syncSettings()
        timedTracker.syncSettings()
    }
}
