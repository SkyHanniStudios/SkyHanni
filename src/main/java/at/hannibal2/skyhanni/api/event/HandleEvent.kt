package at.hannibal2.skyhanni.api.event

import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.IslandTypeTag

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class HandleEvent(
    /**
     * Never pass this. It exists so that every argument of this annotation has to be named.
     * A positional argument lands here, and since [UseNamedArguments] has no entries, it can never match.
     */
    @Suppress("unused")
    vararg val useNamedArguments: UseNamedArguments = [],

    /**
     * If the event should only be received while on SkyBlock.
     */
    val onlyOnSkyblock: Boolean = false,

    /**
     * If the event should only be handled while on SkyBlock, or while
     * outside SkyBlock with one or more certain OutsideSBFeature being enabled.
     */
    val onlyOnSkyblockOrFeatures: Array<OutsideSBFeature> = [],

    /**
     * If the event should only be received while on a specific skyblock island.
     * To specify multiple islands, use [onlyOnIslands] instead.
     */
    val onlyOnIsland: IslandType = IslandType.ANY,

    /**
     * If the event should only be received while on an island within specified
     * [IslandTypeTag]s
     */
    val onlyOnIslandTypeTag: Array<IslandTypeTag> = [],

    /**
     * If the event should only be received while being on specific skyblock islands.
     * To specify only one island, use [onlyOnIsland] instead.
     */
    val onlyOnIslands: Array<IslandType> = [],

    /**
     * The order the event handler will be called in relative to the other handlers of the same event.
     * Lower number means it will be called earlier. See the companion object for predefined priorities.
     */
    val priority: Int = 0,

    /**
     * If the event is cancelled & receiveCancelled is true, then the method will still invoke.
     */
    val receiveCancelled: Boolean = false,
) {
    companion object {
        const val HIGHEST = -2 // First to execute
        const val HIGH = -1
        const val LOW = 1
        const val LOWEST = 2 // Last to execute
    }

    /**
     * Has no entries on purpose, see [useNamedArguments].
     */
    enum class UseNamedArguments
}
