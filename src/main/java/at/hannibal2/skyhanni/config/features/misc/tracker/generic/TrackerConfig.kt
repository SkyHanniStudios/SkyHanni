package at.hannibal2.skyhanni.config.features.misc.tracker.generic

import at.hannibal2.skyhanni.config.core.config.Position
import at.hannibal2.skyhanni.config.features.misc.tracker.settings.TrackerSettings

/**
 * Marker interface for tracker feature configs that live at the top level of a feature's config block.
 *
 * Holds the [TrackerSettings] subclass the [perTrackerConfig] wraps, ensuring the tracker implementation
 * and its config agree on what settings are available.
 *
 * Example:
 * ```
 * class GardenBpsTrackerConfig : TopLevelTrackerConfig<GardenTrackerSettings> {
 *     override val perTrackerConfig: TimedPerTrackerConfig<GardenTrackerSettings> = TimedPerTrackerConfig()
 *     ...
 * }
 * ```
 */
@Suppress("StorageNeedsExpose")
interface TrackerConfig<out Settings : TrackerSettings> {
    var enabled: Boolean
    val perTrackerConfig: PerTrackerConfig<Settings>
    val position: Position
}
