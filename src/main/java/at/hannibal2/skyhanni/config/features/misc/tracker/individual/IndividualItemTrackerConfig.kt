package at.hannibal2.skyhanni.config.features.misc.tracker.individual

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.ItemTrackerSettings
import at.hannibal2.skyhanni.utils.ConfigUtils.jumpToEditor
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption

// Any classes using this will soon be ported, at which point this will be removed. -Dae
@Deprecated("Use `TrackerConfig` instead", replaceWith = ReplaceWith("TrackerConfig"))
class IndividualItemTrackerConfig : GenericIndividualTrackerConfig<ItemTrackerSettings>(
    { ItemTrackerSettings() }
) {
    init {
        configSet.add(this)
    }
    @ConfigOption(
        name = "Universal Settings",
        desc = "Click to open the universal tracker settings."
    )
    @ConfigEditorButton(buttonText = "OPEN")
    val universalTracker: Runnable = Runnable { config::tracker.jumpToEditor() }

    @ConfigOption(
        name = "Sync Settings",
        desc = "Sync these settings with universal tracker settings.\n§c§lTHIS WILL OVERRIDE ALL OF YOUR CURRENT TRACKER SETTINGS!"
    )
    @ConfigEditorButton(buttonText = "SYNC")
    val syncButton: Runnable = Runnable { syncSettings() }
}
