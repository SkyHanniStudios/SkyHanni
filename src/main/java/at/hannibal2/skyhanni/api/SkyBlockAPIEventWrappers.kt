package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelApiProfile
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelPlayerApiJson
import at.hannibal2.skyhanni.events.ProfileViewerDataLoadedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EnumUtils
import at.hannibal2.skyhanni.utils.json.fromJson
import com.google.gson.JsonObject

@SkyHanniModule
object SkyBlockAPIEventWrappers {

    // Called from fabric.mod.json via skyblockapi:imc/pv-profile/v2
    @JvmStatic
    fun onPvLoad(data: JsonObject, modid: String, reasonStr: String) {
        val reason = EnumUtils.enumValueOfOrNull<ProfileViewerDataLoadedEvent.Reason>(
            reasonStr.uppercase()
        ) ?: OTHER

        try {
            // Only sends the active/selected profile, not all profiles
            val profileData = ConfigManager.gson.fromJson<HypixelApiProfile>(data)
            val playerData = HypixelPlayerApiJson(listOf(profileData))

            DelayedRun.runOrNextTick {
                ProfileViewerDataLoadedEvent(playerData, modid, reason).post()
            }
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Error reading hypixel player api data",
                "data" to data,
            )
        }
    }
}
