package at.hannibal2.skyhanni.api

import at.hannibal2.skyhanni.SkyHanniMod.launchCoroutine
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.arguments.EnumArgumentType
import at.hannibal2.skyhanni.data.garden.EliteFarmersLeaderboard
import at.hannibal2.skyhanni.data.garden.FarmingWeightData
import at.hannibal2.skyhanni.data.garden.FarmingWeightData.updateCollections
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteAuctionsResponse
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteBazaarResponse
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteContestsRequest
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteContestsResponse
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteFarmingContest
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteFeastData
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteFeastJson
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteItemResponse
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteLeaderboard
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteLeaderboardType
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.ElitePlayerWeightJson
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.EliteWeightsJson
import at.hannibal2.skyhanni.data.jsonobjects.elitedev.WeightProfile
import at.hannibal2.skyhanni.features.garden.leaderboarddisplays.EliteLeaderboards
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.api.ApiStaticPath
import at.hannibal2.skyhanni.utils.api.ApiStaticPostPath
import at.hannibal2.skyhanni.utils.api.ApiUtils
import at.hannibal2.skyhanni.utils.api.JsonApiResponse
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.fromJson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object EliteDevApi {

    enum class EliteResourceType(private val displayName: String) {
        ITEM("Item"),
        AUCTION("Auction"),
        BAZAAR("Bazaar"),
        ;

        override fun toString() = displayName
    }

    private var spoofProfile = false
    private var playerUuid = ""
    private var playerProfile = ""

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shfetcheliteresource") {
            description = "Fetches the specified Elite resource from $ELITE_DOMAIN"
            category = CommandCategory.DEVELOPER_DEBUG
            argCallback("resource", EnumArgumentType.lowercase<EliteResourceType>()) { resource ->
                CoroutineSettings("shfetcheliteresource command", 10.seconds).launchCoroutine {
                    fetchResourceCommand(resource)
                }
            }
        }
        event.registerBrigadier("shspoofweightprofile") {
            description = "Set yourself to another player for the elite dev api"
            category = CommandCategory.DEVELOPER_DEBUG
            arg("uuid", BrigadierArguments.string()) { uuid ->
                argCallback("profile", BrigadierArguments.string()) { profile ->
                    spoofProfile(getArg(uuid), profile)
                }
            }
            simpleCallback { resetProfile() }
        }
    }

    private fun resetProfile() {
        ChatUtils.chat("Reset weight profile to default!")
        resetLeaderboardData()
    }

    private fun spoofProfile(uuid: String, profile: String) {
        if (uuid.length <= 20) {
            ChatUtils.userError("Invalid uuid!")
            return
        }
        ChatUtils.chat("Setting uuid: $uuid, profile: $profile")
        spoofProfile = true
        playerUuid = uuid
        playerProfile = profile
        resetLeaderboardData()
    }

    private fun resetLeaderboardData() {
        updateCollections(ignoreCooldown = true)
        FarmingWeightData.reset()
        EliteFarmersLeaderboard.reset()
        EliteLeaderboards.resetDisplays()
        EliteLeaderboards.updateDisplays()
    }

    private suspend fun fetchResourceCommand(resourceType: EliteResourceType) = runCatching {
        val startTime = SimpleTimeMark.now()
        val resourcesFetched = when (resourceType) {
            EliteResourceType.ITEM -> fetchItemResources().items.size
            EliteResourceType.AUCTION -> fetchAuctionResources().items.size
            EliteResourceType.BAZAAR -> fetchBazaarResources().products.size
        }
        val elapsedFormat = startTime.passedSince().format()
        if (resourcesFetched == 0) {
            ChatUtils.chat("§cFailed to fetch §e$resourceType §cresources!")
            return@runCatching
        }
        ChatUtils.chat("Fetched $resourcesFetched $resourceType resources in $elapsedFormat.")
    }.onFailure {
        ChatUtils.chat("Failed to fetch $resourceType resources!")
    }

    const val ELITE_DOMAIN = "eliteskyblock.com"

    const val ELITE_URL = "https://$ELITE_DOMAIN"
    const val ELITE_API_URL = "https://api.$ELITE_DOMAIN"
    const val FARMING_WEIGHT_API_NAME = "EliteSkyBlock Farming Weight"
    private const val FARMING_WEIGHT_URL = "$ELITE_API_URL/weight"

    private val contestStatic = ApiStaticPostPath(
        "$ELITE_API_URL/contests/at/now",
        "EliteSkyBlock Farming Contests",
    )

    val apiWeightsStatic = ApiStaticPath(
        "$ELITE_API_URL/weights/all",
        FARMING_WEIGHT_API_NAME,
    )

    private val feastStatic = ApiStaticPostPath(
        "$ELITE_API_URL/harvest-feast/current",
        "EliteSkyblock Harvest Feast Upload"
    )

    private const val LEADERBOARD_URL = "$ELITE_API_URL/leaderboard/"
    private const val LEADERBOARD_API_NAME = "EliteSkyBlock Leaderboard"

    private const val RESOURCE_API_NAME = "EliteSkyBlock Resources"
    private const val RESOURCE_API_URL = "$ELITE_API_URL/resources"

    // <editor-fold desc="Upcoming Contests">
    suspend fun fetchUpcomingContests(): List<EliteFarmingContest> {
        val apiResponse = ApiUtils.getTypedJsonResponse<JsonObject>(contestStatic.toGet())
        val (_, apiData) = apiResponse.assertSuccessWithData() ?: ErrorManager.skyHanniError(
            "Failed to fetch upcoming contests. Please report this error if it continues to occur",
            "apiResponse" to apiResponse,
        )
        val contestResponse = ConfigManager.gson.fromJson<EliteContestsResponse>(apiData)
        return contestResponse.responseContests
    }

    suspend fun submitContests(contests: List<EliteFarmingContest>): Boolean {
        val body = EliteContestsRequest(contests).getBody()
        return ApiUtils.postJson(contestStatic, body).success
    }
    // </editor-fold>

    // <editor-fold desc="Farming Weight">
    private var weightUrl = ""
    private var weightProfileApiResponse: JsonApiResponse<JsonObject>? = null
    suspend fun fetchWeightProfile(localProfile: String): WeightProfile? = try {
        val profile = if (spoofProfile) playerProfile else localProfile
        val uuid = if (spoofProfile) playerUuid else PlayerUtils.getUuid()
        weightUrl = "$FARMING_WEIGHT_URL/$uuid?collections=true"
        ChatUtils.debug(ELITE_API, "Fetching weight profile from $weightUrl")
        weightProfileApiResponse = ApiUtils.getTypedJsonResponse<JsonObject>(weightUrl, apiName = FARMING_WEIGHT_API_NAME)
        val (_, apiData) = weightProfileApiResponse?.assertSuccessWithData()
            ?: throw IllegalStateException("Response was not successful, or data was null")

        val weightData = ConfigManager.gson.fromJson<ElitePlayerWeightJson>(apiData)
        val selectedProfileId = weightData.selectedProfileId

        // Try to find by name first if localProfile is provided
        val selectedProfileEntry = if (localProfile.isNotBlank()) {
            weightData.profiles.firstOrNull {
                it.profileName.equals(profile, ignoreCase = true)
            }
        } else {
            null
        } ?: weightData.profiles.firstOrNull {
            it.profileId == selectedProfileId
        } ?: throw IllegalStateException(
            "No profile found matching the local profile: $profile",
        )
        selectedProfileEntry
    } catch (e: Exception) {
        ErrorManager.logErrorWithData(
            e,
            "Error loading user farming weight\n" +
                "§eLoading the farming weight data from $ELITE_DOMAIN failed!\n" +
                "§eYou can re-enter the garden to try to fix the problem.\n" +
                "§cIf this message repeats, please report it on Discord",
            "weightUrl" to weightUrl,
            "weightApiResponse" to weightProfileApiResponse,
            "localProfile" to localProfile,
        )
        null
    }

    suspend fun fetchApiWeights(): EliteWeightsJson {
        val apiWeightsResponse = ApiUtils.getTypedJsonResponse<JsonObject>(apiWeightsStatic.toGet())
        val (_, apiData) = apiWeightsResponse.assertSuccessWithData() ?: ErrorManager.skyHanniError(
            "Error getting crop weights from $ELITE_DOMAIN",
            "apiWeightsResponse" to apiWeightsResponse,
        )
        return ConfigManager.gson.fromJson<EliteWeightsJson>(apiData)
    }
    // </editor-fold>

    // <editor-fold desc="Weight Leaderboard">
    suspend fun fetchLeaderboardPositions(
        profileId: String,
        lbType: EliteLeaderboardType,
        upcomingCount: Int? = null,
        atRank: Int? = null,
        mode: String? = null,
    ): EliteLeaderboard {
        require(profileId.isNotBlank()) { "Profile ID cannot be blank" }
        val uuid = if (spoofProfile) playerUuid else PlayerUtils.getUuid()

        val upcomingPlayersParam = upcomingCount?.let { "upcoming=$it" }
        val atRankParam = atRank?.let { "atRank=$it" }
        val previousPlayersParam = "previous=1"
        val modeParam = mode?.let { "mode=$it" }
        val params = listOfNotNull(upcomingPlayersParam, atRankParam, previousPlayersParam, modeParam)
        val paramString = if (params.isEmpty()) "" else {
            "?" + params.joinToString("&")
        }
        val lbSuffix = lbType.lbName
        val lbUrl = "$LEADERBOARD_URL$lbSuffix/$uuid/$profileId$paramString"
        ChatUtils.debug(ELITE_API, "Fetching leaderboard information from $lbUrl")

        val lbApiResponse = ApiUtils.getTypedJsonResponse<JsonObject>(lbUrl, apiName = LEADERBOARD_API_NAME)
        val (_, apiData) = lbApiResponse.assertSuccessWithData() ?: ErrorManager.skyHanniError(
            "Error getting weight leaderboard position",
            "url" to lbUrl,
            "apiResponse" to lbApiResponse,
        )
        return ConfigManager.gson.fromJson<EliteLeaderboard>(apiData)
    }
    // </editor-fold>

    // <editor-fold desc="Resources">
    private suspend inline fun <reified T : Any> fetchResources(subUrl: String): T {
        val resourceUrl = "$RESOURCE_API_URL/$subUrl"
        val resourceApiResponse = ApiUtils.getTypedJsonResponse<JsonObject>(resourceUrl, apiName = RESOURCE_API_NAME)
        val (_, apiData) = resourceApiResponse.assertSuccessWithData() ?: ErrorManager.skyHanniError(
            "Error getting resources from $ELITE_DOMAIN",
            "resourceUrl" to resourceUrl,
            "resourceApiResponse" to resourceApiResponse,
        )
        return ConfigManager.gson.fromJson<T>(apiData)
    }

    private suspend fun fetchItemResources() = fetchResources<EliteItemResponse>("items")
    private suspend fun fetchAuctionResources() = fetchResources<EliteAuctionsResponse>("auctions")
    private suspend fun fetchBazaarResources() = fetchResources<EliteBazaarResponse>("bazaar")
    // </editor-fold>

    // <editor-fold desc="Harvest Feast">
    suspend fun fetchHarvestFeastData(): EliteFeastData {
        val res = ApiUtils.getTypedJsonResponse<JsonObject>(feastStatic.toGet())
        val (_, apiData) = res.assertSuccessWithData() ?: ErrorManager.skyHanniError(
            "Failed to fetch the next Harvest Feast data. Please report this error if it continues to occur",
            "requestUrl" to feastStatic.toGet(),
            "feastApiResponse" to res,
        )
        return ApiUtils.serializeNullsGson.fromJson<EliteFeastData>(apiData)
    }

    suspend fun submitHarvestFeast(postData: EliteFeastJson): JsonApiResponse<JsonElement> {
        return ApiUtils.postJson(feastStatic, postData.getBody())
    }
    // </editor-fold>
}
