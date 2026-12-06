package at.hannibal2.skyhanni.config.features.misc.tracker.timed

import at.hannibal2.skyhanni.config.features.misc.tracker.settings.ItemTrackerSettings

class TimedIndividualItemTrackerConfig : TimedGenericIndividualConfig<ItemTrackerSettings>(
    { ItemTrackerSettings() }
) {
    init {
        configSet.add(this)
    }
}
