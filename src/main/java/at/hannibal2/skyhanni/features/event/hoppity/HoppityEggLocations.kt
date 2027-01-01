package at.hannibal2.skyhanni.features.event.hoppity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.HoppityEggLocationsJson
import at.hannibal2.skyhanni.events.ProfileJoinEvent
import at.hannibal2.skyhanni.events.ProfileViewerDataLoadedEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.api.ApiUtils
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawColor
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText

@SkyHanniModule
object HoppityEggLocations {

    private val collectedEggStorage: MutableMap<IslandType, MutableSet<LorenzVec>>
        get() = CFApi.profileStorage?.collectedEggLocations ?: mutableMapOf()

    var apiEggLocations: Map<IslandType, Map<String, LorenzVec>> = emptyMap()

    val islandLocations
        get() = apiEggLocations[SkyBlockUtils.currentIsland]?.values?.toSet().orEmpty()

    val islandCollectedLocations
        get() = collectedEggStorage[SkyBlockUtils.currentIsland]?.toSet().orEmpty()

    fun getEggsIn(islandType: IslandType): Set<LorenzVec> {
        return collectedEggStorage[islandType].orEmpty()
    }

    var locationCount = 0
        private set
    var collectedLocationCount = 0
        private set

    val foundAllOnThisIsland: Boolean
        get() {
            val config = HoppityEggsManager.config.unclaimedEggs
            if (!config.enabled || !config.showCollectedLocationCount) return false
            return locationCount > 0 && collectedLocationCount >= locationCount
        }

    private fun updateLocationCounts() {
        val locations = islandLocations
        val collected = islandCollectedLocations
        locationCount = locations.size
        collectedLocationCount = if (ApiUtils.isLegacyHoppityLocationCountingDisabled()) {
            collected.count { it in locations }
        } else {
            collected.size.coerceAtMost(locations.size)
        }
    }

    @HandleEvent
    private fun onConfigLoad() = updateLocationCounts()

    @HandleEvent
    fun onIslandChange() = updateLocationCounts()

    fun hasCollectedEgg(location: LorenzVec): Boolean = islandCollectedLocations.contains(location)

    @HandleEvent(priority = HandleEvent.LOWEST)
    private fun onRepoReload(event: RepositoryReloadEvent) {
        // TODO: split Chocolate Factory and Hoppity repo data
        val data = event.getConstant<HoppityEggLocationsJson>("HoppityEggLocations")
        apiEggLocations = data.apiEggLocations
        updateLocationCounts()
    }

    fun saveNearestEgg() {
        val location = islandLocations.minByOrNull { it.distanceSqToPlayer() } ?: return
        if (location.distanceSqToPlayer() > 100) {
            ErrorManager.skyHanniError(
                "Player far from any known egg location!",
                "island" to SkyBlockUtils.currentIsland,
                "distanceSqToPlayer" to location.distanceSqToPlayer(),
                "playerLocation" to LocationUtils.playerLocation(),
                "closestKnownEgg" to location,
            )
        }

        saveEggLocation(SkyBlockUtils.currentIsland, location)
    }

    private fun saveEggLocation(island: IslandType, location: LorenzVec) {
        val locations = collectedEggStorage.getOrPut(island) { mutableSetOf() }
        locations += location
        updateLocationCounts()
    }

    private var loadedNeuThisProfile = false

    @HandleEvent
    fun onProfileJoin(event: ProfileJoinEvent) {
        loadedNeuThisProfile = false
    }

    @HandleEvent
    fun onProfileViewerDataLoaded(event: ProfileViewerDataLoadedEvent) {
        if (loadedNeuThisProfile || !HoppityEggsManager.config.waypoints.loadFromNeuPv) return
        if (event.reason != OPEN) return

        val rawLocations = event.getCurrentPlayerData()?.events?.easter?.rabbits?.collectedLocations ?: return
        loadedNeuThisProfile = true

        val apiCollectedLocations = rawLocations.values.flatten()

        val collectedEggsApiData = mutableMapOf<IslandType, MutableSet<LorenzVec>>()

        for ([island, locationNameToCoords] in apiEggLocations) {
            val coords = apiCollectedLocations.mapNotNull { locationNameToCoords[it] }
            collectedEggsApiData[island] = coords.toMutableSet()
        }

        val storedEggLocationCount = collectedEggStorage.values.sumOf { it.size }
        val diff = apiCollectedLocations.size - storedEggLocationCount
        if (diff <= 0) return

        val locationStr = StringUtils.pluralize(diff, "location", "locations")

        val message = "Click here to load $diff more collected egg $locationStr from ${event.modName}!"

        ChatUtils.clickableChat(
            message = message,
            onClick = {
                loadApiCollectedEggs(collectedEggsApiData)
                ChatUtils.chat("Updated Hoppity egg location data!")
            },
            oneTimeClick = true,
        )
    }

    private fun loadApiCollectedEggs(locations: Map<IslandType, Set<LorenzVec>>) {
        for ([island, coordinates] in locations.entries) {
            coordinates.forEach { saveEggLocation(island, it) }
        }
    }

    /* Debug logic, enabled using /shtoggleegglocationdebug */
    private var showEggLocationsDebug = false

    private fun toggleDebug() {
        showEggLocationsDebug = !showEggLocationsDebug
        val enabledDisabled = if (showEggLocationsDebug) "§aEnabled" else "§cDisabled"
        ChatUtils.chat("$enabledDisabled hoppity egg location debug viewer.")
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!showEggLocationsDebug) return
        val apiLocations = apiEggLocations[SkyBlockUtils.currentIsland] ?: return
        val collectedLocations = islandCollectedLocations
        for ([name, location] in apiLocations) {
            val isCollected = collectedLocations.contains(location)
            val color = if (isCollected) LorenzColor.GREEN.toChromaColor() else LorenzColor.RED.toChromaColor()

            event.drawColor(location, color, false, 0.5f)
            event.drawDynamicText(location.up(0.5), "§a$name", 1.2)
            if (location.distanceSqToPlayer() < 100) {
                event.drawDynamicText(location.up(0.5), location.toCleanString(), 1.0, yOff = 12f)
            }
        }
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtoggleegglocationdebug") {
            description = "Shows Hoppity egg locations with their internal API names and status."
            category = CommandCategory.DEVELOPER_TEST
            simpleCallback { toggleDebug() }
        }
    }
}
