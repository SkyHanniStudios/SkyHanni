package at.hannibal2.skyhanni.config.features.misc.tracker.timed

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.TrackerSettings

class TimedIndividualTrackerConfig : TimedGenericIndividualConfig<TrackerSettings>(
    { TrackerSettings() }
) {
    init {
        configSet.add(this)
    }
}
