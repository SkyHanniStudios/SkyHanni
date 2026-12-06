package at.hannibal2.skyhanni.config.features.misc.tracker.individual

import at.hannibal2.skyhanni.config.features.misc.tracker.generic.TrackerSettings

class IndividualTrackerConfig : GenericIndividualTrackerConfig<TrackerSettings>(
    { TrackerSettings() }
) {
    init {
        configSet.add(this)
    }

}
