package at.hannibal2.skyhanni.config.features.misc.tracker.individual

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.TrackerSettings

class IndividualTrackerConfig : GenericIndividualTrackerConfig<TrackerSettings>(
    { TrackerSettings() }
) {
    init {
        configSet.add(this)
    }

}
