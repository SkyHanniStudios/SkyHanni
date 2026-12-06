package at.hannibal2.skyhanni.config.features.misc.tracker.timed

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.ItemTrackerSettings

// Any classes using this will soon be ported, at which point this will be removed. -Dae
@Deprecated("Use `TrackerConfig` instead", replaceWith = ReplaceWith("TrackerConfig"))
class TimedIndividualItemTrackerConfig : TimedGenericIndividualConfig<ItemTrackerSettings>(
    { ItemTrackerSettings() }
) {
    init {
        configSet.add(this)
    }
}
