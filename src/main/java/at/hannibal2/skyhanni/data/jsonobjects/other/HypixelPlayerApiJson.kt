package at.hannibal2.skyhanni.data.jsonobjects.other

import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFish
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishManager
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.json.SkyHanniAdaptable
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName

data class HypixelPlayerApiJson(
    @Expose val profiles: List<HypixelApiProfile>,
)

@KSerializable
data class HypixelApiProfile(
    @Expose val members: Map<String, HypixelApiPlayer>,
    @Expose @SerializedName("cute_name") val profileName: String,
)

@KSerializable
data class HypixelApiPlayer(
    @Expose @SerializedName("trophy_fish") val trophyFish: HypixelApiTrophyFish,
    @Expose val events: HypixelApiEvents,
    @Expose @SerializedName("nether_island_player_data") val netherData: HypixelApiFactionInfo,
)

@KSerializable
data class HypixelApiEvents(
    @Expose val easter: HypixelApiEasterEvent,
)

@KSerializable
data class HypixelApiEasterEvent(
    @Expose val rabbits: HypixelApiRabbits,
)

@KSerializable
data class HypixelApiRabbits(
    @Expose @SerializedName("collected_locations") val collectedLocations: Map<String, List<String>>,
)

@KSerializable
data class HypixelApiTrophyFishTypeData(
    val totalCaught: Int,
    val tierCaught: Map<TrophyRarity, Int>,
)

@KSerializable
data class HypixelApiTrophyFish(
    @Expose @SerializedName("total_caught") val totalCaught: Int,
    val caught: TrophyFishManager.HypixelFishMap = enumMapOf(),
    @Expose @SerializedName("last_caught") val lastCaught: String? = null,
) : SkyHanniAdaptable<HypixelApiTrophyFish> {
    private constructor(json: JsonObject) : this(
        totalCaught = json.get("total_caught").asInt,
        caught = json.readHypixelTrophyFish(),
        lastCaught = json.get("last_caught").asString,
    )

    // We only use this adapter for loading, never for storage.
    override fun toJsonString(): String = ""
    companion object : SkyHanniAdaptable.Factory<HypixelApiTrophyFish> {
        override val acceptsJsonObject = true
        /**
         * Returns the hypixel trophy fish on the receiver [JsonObject].
         * Because Hypixel flat-maps all trophy fish keys onto one `trophy_fish` object, we have to manually write an extractor,
         * that 'groups together,' the fish of the same name, before flattening the entries into [HypixelApiTrophyFishTypeData].
         */
        private fun JsonObject.readHypixelTrophyFish() = TrophyFish.entries.associateWith { enumFish ->
            val baseKey = enumFish.name.lowercase()
            val rarityMap = TrophyRarity.entries.associateWith { enumRarity ->
                val rarityKey = "${baseKey}_${enumRarity.name.lowercase()}"
                runCatching { this[rarityKey].asInt }.getOrNull() ?: 0
            }
            val totalCount = runCatching { this[baseKey].asInt }.getOrNull() ?: rarityMap.values.sum()

            HypixelApiTrophyFishTypeData(totalCount, rarityMap)
        }

        override fun fromJsonString(json: String): HypixelApiTrophyFish = runCatching {
            val jsonObject = JsonParser.parseString(json).asJsonObject
            HypixelApiTrophyFish(jsonObject)
        }.getOrDefault(HypixelApiTrophyFish(0))
    }
}

@KSerializable
data class HypixelApiFactionInfo(
    @Expose @SerializedName("barbarians_reputation") val barbarianReputation: Int,
    @Expose @SerializedName("mages_reputation") val mageReputation: Int,
    @Expose @SerializedName("selected_faction") val currentFaction: String?,
)
