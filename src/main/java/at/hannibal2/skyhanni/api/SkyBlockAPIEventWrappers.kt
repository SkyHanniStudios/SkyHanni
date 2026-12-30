package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelApiProfile
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelApiTrophyFish
import at.hannibal2.skyhanni.data.jsonobjects.other.HypixelPlayerApiJson
import at.hannibal2.skyhanni.events.ProfileViewerDataLoadedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EnumUtils
import at.hannibal2.skyhanni.utils.NumberUtil.isInt
import at.hannibal2.skyhanni.utils.json.BaseGsonBuilder
import at.hannibal2.skyhanni.utils.json.fromJson
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import com.google.gson.JsonObject
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

@SkyHanniModule
object SkyBlockAPIEventWrappers {
    private val sbpvV2Avaliable by lazy {
        PlatformUtils.isModVersionAtLeast("skyblockapi", "4.3.11")
    }

    // Copied from NeuEventWrappers
    private val hypixelApiGson by lazy {
        BaseGsonBuilder.gson()
            .registerTypeAdapter(
                HypixelApiTrophyFish::class.java,
                object : TypeAdapter<HypixelApiTrophyFish>() {
                    @Suppress("EmptyFunctionBlock")
                    override fun write(out: JsonWriter, value: HypixelApiTrophyFish) {
                    }

                    override fun read(reader: JsonReader): HypixelApiTrophyFish {
                        val trophyFish = mutableMapOf<String, Int>()
                        var totalCaught = 0
                        reader.beginObject()
                        while (reader.hasNext()) {
                            val key = reader.nextName()
                            if (key == "total_caught") {
                                totalCaught = reader.nextInt()
                                continue
                            }
                            if (reader.peek() == JsonToken.NUMBER) {
                                val valueAsString = reader.nextString()
                                if (valueAsString.isInt()) {
                                    trophyFish[key] = valueAsString.toInt()
                                    continue
                                }
                            }
                            reader.skipValue()
                        }
                        reader.endObject()
                        return HypixelApiTrophyFish(totalCaught, trophyFish)
                    }
                }.nullSafe(),
            )
            .create()
    }

    // Called from fabric.mod.json via skyblockapi:imc/pv-profile/v2
    // TODO: Remove in mc 27.1
    @JvmStatic
    fun onPvLoad(data: JsonObject) {
        if (sbpvV2Avaliable) return
        postPvEvent(data, "skyblockpv", OPEN)
    }

    // Called from fabric.mod.json via skyblockapi:imc/pv-profile/v2
    @JvmStatic
    fun onPv2Load(data: JsonObject, modid: String, reasonStr: String) {
        val reason = EnumUtils.enumValueOfOrNull<ProfileViewerDataLoadedEvent.Reason>(
            reasonStr.uppercase()
        ) ?: OTHER

        postPvEvent(data, modid, reason)
    }

    private fun postPvEvent(data: JsonObject, modid: String, reason: ProfileViewerDataLoadedEvent.Reason) {
        try {
            // Only sends the active/selected profile, not all profiles
            val profileData = hypixelApiGson.fromJson<HypixelApiProfile>(data)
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
