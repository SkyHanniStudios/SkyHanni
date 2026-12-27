package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EnumUtils
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import java.util.EnumSet

// TODO maybe rename this class to IslandTypeGroup
/**
 * Each [IslandTypeTag] consists of one or more [IslandType] or [IslandTypeTag]
 */
enum class IslandTypeTag(vararg types: Any) {

    PRIVATE_ISLAND(IslandType.PRIVATE_ISLAND, IslandType.PRIVATE_ISLAND_GUEST),
    GARDEN_ISLAND(IslandType.GARDEN, IslandType.GARDEN_GUEST),
    PERSONAL_ISLAND(PRIVATE_ISLAND, GARDEN_ISLAND),

    IS_COLD(IslandType.DWARVEN_MINES, IslandType.MINESHAFT, IslandType.SAFARI),
    NORMAL_MINING(IslandType.GOLD_MINES, IslandType.DEEP_CAVERNS),
    ADVANCED_MINING(IslandType.DWARVEN_MINES, IslandType.MINESHAFT, IslandType.CRYSTAL_HOLLOWS),
    MINING(NORMAL_MINING, ADVANCED_MINING),
    CUSTOM_MINING(ADVANCED_MINING, IslandType.THE_END, IslandType.CRIMSON_ISLE, IslandType.SPIDER_DEN),

    FORAGING_CUSTOM_TREES(IslandType.GALATEA, IslandType.TORRHUS_CANYON),
    FORAGING(FORAGING_CUSTOM_TREES, IslandType.THE_PARK),

    HOPPITY_DISALLOWED(IslandType.THE_RIFT, IslandType.KUUDRA_ARENA, IslandType.CATACOMBS, IslandType.MINESHAFT, IslandType.SAFARI),
    HAS_SHOWCASES(PRIVATE_ISLAND, IslandType.HUB, IslandType.CRIMSON_ISLE),
    CONTESTS_SHOWN(IslandType.GARDEN, IslandType.HUB, IslandType.THE_FARMING_ISLANDS),
    HAS_OWN_PESTS(IslandType.GARDEN, IslandType.TORRHUS_CANYON),
    HAS_EXPERIMENT_TABLE(PRIVATE_ISLAND, IslandType.DEEP_CAVERNS),

    /** Busy islands are islands where a player is doing something considered 'important'. */
    BUSY(IslandType.DARK_AUCTION, IslandType.MINESHAFT, IslandType.THE_RIFT, IslandType.SAFARI, IslandType.NONE, IslandType.UNKNOWN),

    /** islands without npc locations that are fixed. */
    NO_FIXED_NPC_LOCATIONS(
        IslandType.PRIVATE_ISLAND, IslandType.PRIVATE_ISLAND_GUEST, IslandType.KUUDRA_ARENA,
        IslandType.CATACOMBS,
        IslandType.GARDEN,
        IslandType.GARDEN_GUEST,
        IslandType.MINESHAFT,
        IslandType.NONE,
        IslandType.ANY,
        IslandType.UNKNOWN,
    ),
    FISHING_HOTSPOT(
        IslandType.BACKWATER_BAYOU,
        IslandType.LOTUS_ATOLL,
        IslandType.HUB,
        IslandType.THE_PARK,
        IslandType.CRIMSON_ISLE,
        IslandType.WINTER,
        IslandType.SPIDER_DEN,
        IslandType.TORRHUS_CANYON,
    ),
    WORMHOLE(
        IslandType.LOTUS_ATOLL,
        IslandType.CRIMSON_ISLE,
    ),
    ;

    private val types: EnumSet<IslandType> = types.fold(
        EnumSet.noneOf(IslandType::class.java),
    ) { set, islandType ->
        set.apply {
            when (islandType) {
                is IslandTypeTag -> addAll(islandType.types)
                is IslandType -> add(islandType)
                else -> error("Invalid type: $islandType")
            }
        }
    }

    private fun update(newValues: List<String>) {
        types.clear()
        newValues.mapNotNullTo(types) { EnumUtils.enumValueOfOrNull<IslandType>(it.uppercase()) }
    }

    fun isInIsland(): Boolean = SkyBlockUtils.inSkyBlock && contains(SkyBlockUtils.currentIsland)

    operator fun contains(type: IslandType) = type in types

    fun getTypes(): Set<IslandType> = types.toSet()

    @SkyHanniModule
    companion object {

        fun Collection<IslandTypeTag>.isInAnyIsland(): Boolean = any { it.isInIsland() }

        private val repoReloadCoroutine = CoroutineSettings("island type tag repo reload")

        @HandleEvent
        fun onRepoReload(event: RepositoryReloadEvent) = repoReloadCoroutine.launch {
            event.getConstantAsync<Map<String, List<String>>>("IslandTypeTags").forEach { [name, values] ->
                EnumUtils.enumValueOfOrNull<IslandTypeTag>(name.uppercase())?.update(values)
            }
        }
    }
}
