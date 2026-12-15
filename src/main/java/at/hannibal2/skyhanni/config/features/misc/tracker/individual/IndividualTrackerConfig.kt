package at.hannibal2.skyhanni.config.features.misc.tracker.individual

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.TrackerSettings

// Any classes using this will soon be ported, at which point this will be removed. -Dae
@Deprecated("Use `TrackerConfig` instead", replaceWith = ReplaceWith("TrackerConfig"))
class IndividualTrackerConfig : GenericIndividualTrackerConfig<TrackerSettings>(
    { TrackerSettings() }
) {
    init {
        configSet.add(this)
    }

}
