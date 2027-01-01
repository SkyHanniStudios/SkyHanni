package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.HypixelData
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelPlayerApiJson
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.system.PlatformUtils

/**
 * Posted on the game thread when a profile viewer mod has loaded the API data of the selected profile.
 *
 * @param playerData The loaded API data, it only contains the selected profile.
 * @param modid The mod id of the profile viewer, e.g. `skyblockpv` or `skyblocker`.
 * @param reason Why the data was loaded, only [Reason.OPEN] means that the player opened the profile viewer.
 */
@PrimaryFunction("onProfileViewerDataLoaded")
class ProfileViewerDataLoadedEvent(val playerData: HypixelPlayerApiJson, val modid: String, val reason: Reason) : SkyHanniEvent() {
    fun getCurrentProfileData() = playerData.profiles.firstOrNull {
        it.profileName.equals(HypixelData.profileName, ignoreCase = true)
    }

    fun getCurrentPlayerData() = getCurrentProfileData()?.members?.get(PlayerUtils.getUuid())

    val modName: String by lazy {
        PlatformUtils.getModName(modid) ?: modid
    }

    enum class Reason {
        OPEN,
        BACKGROUND_SYNC,
        OTHER,
    }
}

@PrimaryFunction("onProfileDataReady")
class ProfileDataReadyEvent : SkyHanniEvent()
