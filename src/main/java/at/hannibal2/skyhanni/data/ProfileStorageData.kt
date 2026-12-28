package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.SackData
import at.hannibal2.skyhanni.config.StorageData
import at.hannibal2.skyhanni.config.storage.OrderedWaypointsRoutes
import at.hannibal2.skyhanni.config.storage.PlayerSpecificStorage
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.ProfileDataReadyEvent
import at.hannibal2.skyhanni.events.ProfileJoinEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.hypixel.HypixelJoinEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object ProfileStorageData {

    var playerSpecific: PlayerSpecificStorage? = null
        private set

    var profileSpecific: ProfileSpecificStorage? = null
        private set

    var loaded = false
        private set

    var repoReady = false
        private set

    private var noTabListTime = SimpleTimeMark.farPast()

    private var sackPlayers: SackData.PlayerSpecific? = null
    var sackProfiles: SackData.ProfileSpecific? = null
        private set

    private var hypixelDataLoaded = false

    private var storagePlayer: StorageData.PlayerSpecific? = null
    var storageProfiles: StorageData.ProfileSpecific? = null
        private set

    private var petPlayers: PetDataStorage.PlayerSpecific? = null
    var petProfiles: PetDataStorage.ProfileSpecific? = null
        private set

    var orderedWaypointsRoutes: OrderedWaypointsRoutes? = null
        private set

    private var activeProfileName: String? = null
    private var profileJoinAttempt = 0

    private fun postProfileDataReadyIfPossible() {
        if (!loaded || !repoReady) return

        ProfileDataReadyEvent().post()
    }

    @HandleEvent
    private fun onRepoReload() {
        repoReady = true
        postProfileDataReadyIfPossible()
    }

    @HandleEvent(priority = HandleEvent.HIGHEST)
    fun onProfileJoin(event: ProfileJoinEvent) {
        activeProfileName = event.name
        profileJoinAttempt++

        resetProfileData()

        val attempt = profileJoinAttempt
        if (tryLoadProfileSpecific(event.name)) return

        DelayedRun.runDelayed(10.seconds) {
            // Ignore retries belonging to an older profile join.
            if (attempt != profileJoinAttempt) return@runDelayed

            if (tryLoadProfileSpecific(event.name)) return@runDelayed

            ErrorManager.skyHanniError(
                "Failed to load your profile data after delayed retry",
                "profileName" to event.name,
                "onHypixel" to SkyBlockUtils.onHypixel,
                "HypixelData.hypixelLive" to HypixelData.hypixelLive,
                "HypixelData.hypixelAlpha" to HypixelData.hypixelAlpha,
                "sidebarLinesFormatted" to ScoreboardData.sidebarLinesFormatted,
                "playerSpecific" to (playerSpecific != null),
                "sackPlayers" to (sackPlayers != null),
                "storagePlayer" to (storagePlayer != null),
                "petPlayers" to (petPlayers != null),
                "orderedWaypointsRoutes" to (orderedWaypointsRoutes != null),
            )
        }
    }

    /**
     * Clears only the currently active profile data.
     * Player-specific storage remains available.
     */
    private fun resetProfileData() {
        loaded = false

        profileSpecific = null
        sackProfiles = null
        storageProfiles = null
        petProfiles = null

        noTabListTime = SimpleTimeMark.farPast()
    }

    /**
     * Attempts to load all profile-specific storage.
     *
     * Returns false if any required player-specific storage is unavailable.
     */
    private fun tryLoadProfileSpecific(profileName: String): Boolean {
        if (activeProfileName != profileName) return false

        val player = playerSpecific ?: return false
        val sacks = sackPlayers ?: return false
        val storage = storagePlayer ?: return false
        val pets = petPlayers ?: return false

        // Waypoints are also initialized with player-specific data.
        if (orderedWaypointsRoutes == null) return false

        loadProfileSpecific(
            playerSpecific = player,
            sackPlayer = sacks,
            storagePlayer = storage,
            petPlayer = pets,
            profileName = profileName,
        )

        return true
    }

    @HandleEvent
    fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (!event.isWidget(TabWidget.PROFILE)) return
        noTabListTime = if (event.isClear()) SimpleTimeMark.now() else SimpleTimeMark.farPast()
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onSecondPassed() {
        if (noTabListTime.isFarPast() || noTabListTime.passedSince() < 10.seconds) return

        playerSpecific?.let {
            // Do not try to load the data when Hypixel has not yet sent the profile loaded message
            if (it.multipleProfiles && !hypixelDataLoaded) return
        }

        noTabListTime = SimpleTimeMark.now()
        val foundSkyBlockTabList = TabWidget.AREA.isActive
        if (foundSkyBlockTabList) {
            if (HypixelData.profileName.isNotEmpty()) {
                ChatUtils.debug("Profile widget missing but we already got profile name, skipping warning")
                noTabListTime = SimpleTimeMark.farPast()
                return
            }
            ChatUtils.clickableChat(
                "§cCannot read profile name from tab list! Open /widget and make sure the Profile Widget " +
                    "is enabled and visible.",
                onClick = {
                    HypixelCommands.widget()
                },
                "§eClick to run /widget!",
                replaceSameMessage = true,
            )
        } else {
            ChatUtils.chat(
                "§cExtra Information from Tab list not found! " +
                    "Enable it: SkyBlock Menu ➜ Settings ➜ Personal ➜ User Interface ➜ Player List Info",
                replaceSameMessage = true,
            )
        }
    }

    private fun loadProfileSpecific(
        playerSpecific: PlayerSpecificStorage,
        sackPlayer: SackData.PlayerSpecific,
        storagePlayer: StorageData.PlayerSpecific,
        petPlayer: PetDataStorage.PlayerSpecific,
        profileName: String,
    ) {
        noTabListTime = SimpleTimeMark.farPast()

        // Resolve all profile-specific storage before marking it loaded.
        val newProfileSpecific = playerSpecific.profiles.getOrPut(profileName) { ProfileSpecificStorage() }
        val newSackProfiles = sackPlayer.profiles.getOrPut(profileName) { SackData.ProfileSpecific() }
        val newStorageProfiles = storagePlayer.profiles.getOrPut(profileName) { StorageData.ProfileSpecific() }
        val newPetProfiles = petPlayer.profiles.getOrPut(profileName) { PetDataStorage.ProfileSpecific() }

        profileSpecific = newProfileSpecific
        sackProfiles = newSackProfiles
        storageProfiles = newStorageProfiles
        petProfiles = newPetProfiles

        loaded = true

        postProfileDataReadyIfPossible()
    }

    @HandleEvent
    fun onHypixelJoin(event: HypixelJoinEvent) {
        // Invalidate any pending profile load retries.
        profileJoinAttempt++
        activeProfileName = null
        resetProfileData()

        val playerUuid = PlayerUtils.getRawUuid()
        playerSpecific = SkyHanniMod.feature.storage.players.getOrPut(playerUuid) { PlayerSpecificStorage() }
        sackPlayers = SkyHanniMod.sackData.players.getOrPut(playerUuid) { SackData.PlayerSpecific() }
        storagePlayer = SkyHanniMod.storageData.players.getOrPut(playerUuid) { StorageData.PlayerSpecific() }
        petPlayers = SkyHanniMod.petData.players.getOrPut(playerUuid) { PetDataStorage.PlayerSpecific() }
        orderedWaypointsRoutes = SkyHanniMod.orderedWaypointsRoutesData
    }

    @HandleEvent
    fun onWorldChange() {
        hypixelDataLoaded = false
    }

    fun profileJoinMessage() {
        hypixelDataLoaded = true
        playerSpecific?.multipleProfiles = true
    }
}
