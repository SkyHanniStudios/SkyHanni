package at.hannibal2.skyhanni.features.mining.eventtracker

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.BossbarData
import at.hannibal2.skyhanni.data.HypixelData
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.BossbarUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.api.ApiStaticGetPath
import at.hannibal2.skyhanni.utils.api.ApiStaticPostPath
import at.hannibal2.skyhanni.utils.api.ApiUtils
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.fromJson
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.google.gson.JsonPrimitive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object MiningEventTracker {

    private val config get() = SkyHanniMod.feature.mining.miningEvent
    private val patternGroup = RepoPattern.group("mining.eventtracker")
    private const val MINING_API_NAME = "Soopy Mining Events"
    private const val MINING_URL = "https://api.soopy.dev/skyblock/chevents"

    private val miningFetchStatic = ApiStaticGetPath("$MINING_URL/get", MINING_API_NAME, silentError = !SkyBlockUtils.debug)
    private val miningSendStatic = ApiStaticPostPath("$MINING_URL/set", MINING_API_NAME)

    // <editor-fold desc="Patterns">
    /**
     * REGEX-TEST: PASSIVE EVENT BETTER TOGETHER RUNNING FOR 06:34
     */
    private val bossbarPassivePattern by patternGroup.pattern(
        "bossbar.passive.colorless",
        "PASSIVE EVENT (?<event>.+) RUNNING FOR (?<time>\\S+)",
    )

    /**
     * REGEX-TEST: EVENT RAFFLE ACTIVE IN FAR RESERVE for 01:03
     */
    private val bossbarActivePattern by patternGroup.pattern(
        "bossbar.active.colorless",
        "EVENT (?<event>.+) ACTIVE IN (?<area>.+) for (?<time>\\S+)",
    )

    /**
     * WRAPPED-REGEX-TEST: "                    BETTER TOGETHER STARTED!"
     * WRAPPED-REGEX-FAIL: "  SLAYER QUEST STARTED!"
     */
    private val eventStartedPattern by patternGroup.pattern(
        "started.colorless",
        """\s++(?!.*SLAYER)(?<event>.+) STARTED!""",
    )

    /**
     * WRAPPED-REGEX-TEST: "                      BETTER TOGETHER ENDED!"
     */
    private val eventEndedPattern by patternGroup.pattern(
        "ended.colorless",
        "\\s+(?<event>.+) ENDED!",
    )
    // </editor-fold>

    private val defaultCooldown = 1.minutes

    private var eventEndTime = SimpleTimeMark.farPast()
    private var lastSentEvent: MiningEventType? = null

    private var canRequestAt = SimpleTimeMark.farPast()

    var apiErrorCount = 0
    val apiError get() = apiErrorCount > 0

    @HandleEvent
    fun onWorldChange() {
        eventEndTime = SimpleTimeMark.farPast()
        lastSentEvent = null
    }

    @HandleEvent
    fun onBossbarChange(event: BossbarUpdateEvent) {
        if (!isMiningIsland()) return
        if (SkyBlockUtils.lastWorldSwitch.passedSince() < 5.seconds) return
        if (!eventEndTime.isInPast()) {
            return
        }
        val cleanBossBar = event.bossbar.removeColor()

        bossbarPassivePattern.matchMatcher(cleanBossBar) {
            sendData(group("event"), group("time"))
        }
        bossbarActivePattern.matchMatcher(cleanBossBar) {
            sendData(group("event"), group("time"))
        }
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isMiningIsland()) return

        eventStartedPattern.matchMatcher(event.cleanMessage) {
            sendData(group("event"), null)
        }
        eventEndedPattern.matchMatcher(event.cleanMessage) {
            lastSentEvent = null
        }
    }

    private val fetchDataCoroutine = CoroutineSettings("mining event tracker fetch data").withIOContext()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onSecondPassed() {
        if (!config.enabled) return
        if (!config.outsideMining && !isMiningIsland()) return
        if (!canRequestAt.isInPast()) return

        fetchDataCoroutine.launch {
            fetchData()
        }
    }

    private fun sendData(eventName: String, time: String?) {
        // Option to opt out of data sending
        if (!config.allowDataSharing) return
        if (HypixelData.hypixelAlpha) return

        // we now ignore mineshaft events.
        if (IslandType.MINESHAFT.isInIsland()) return

        val eventType = MiningEventType.fromEventName(eventName) ?: run {
            if (!config.enabled) return
            ErrorManager.logErrorWithData(
                Exception("UnknownMiningEvent"), "Unknown mining event detected from string $eventName",
                "eventName" to eventName,
                "bossbar" to BossbarData.getBossbar(),
                "serverType" to SkyBlockUtils.currentIsland,
                "fromChat" to (time == null),
            )
            return
        }

        if (!IslandType.DWARVEN_MINES.isInIsland() && eventType.dwarvenSpecific) return

        if (lastSentEvent == eventType) return
        lastSentEvent = eventType

        val timeRemaining = if (time == null) {
            eventType.defaultLength
        } else {
            TimeUtils.getDuration(time)
        }
        eventEndTime = SimpleTimeMark.now() + timeRemaining

        val serverId = HypixelData.serverId ?: return

        val miningEventData = MiningEventDataSend(
            SkyBlockUtils.currentIsland,
            serverId,
            eventType,
            timeRemaining.inWholeMilliseconds,
            PlayerUtils.getUuid(),
        )
        val miningEventJson = ConfigManager.gson.toJson(miningEventData)

        if (apiError) {
            ChatUtils.debug("blocked sending mining event data: api error")
            return
        }
        SkyHanniMod.launchIOCoroutine("mining event tracker send data") {
            sendData(miningEventJson)
        }
    }

    private suspend fun sendData(json: String) {
        val [_, data] = ApiUtils.postJson(miningSendStatic, json).assertSuccessWithData() ?: return

        val formattedResponse = ConfigManager.gson.fromJson<MiningEventDataReceive>(data)
        if (!formattedResponse.success && config.enabled) {
            ErrorManager.logErrorWithData(
                Exception("PostFailure"), "Sending mining event data was unsuccessful",
                "cause" to formattedResponse.cause,
                "sentData" to json,
            )
        }
    }

    @HandleEvent
    private fun onIslandJoin() {
        if (apiError) canRequestAt = SimpleTimeMark.now()
    }

    private suspend fun fetchData() {
        canRequestAt = SimpleTimeMark.now() + defaultCooldown
        val [_, receivedData] = ApiUtils.getJsonResponse(miningFetchStatic).assertSuccessWithData() ?: run {
            apiErrorCount++
            canRequestAt = SimpleTimeMark.now() + 20.minutes
            return
        }
        val miningEventData = ConfigManager.gson.fromJson<MiningEventDataReceive>(receivedData)

        if (!miningEventData.success) {
            apiErrorCount++
            canRequestAt = SimpleTimeMark.now() + 20.minutes
            if (receivedData.toString().trim() == "{}") ChatUtils.chat(
                "§cFailed loading Mining Event data!\n" +
                    "§cPlease wait until the server-problem fixes itself! There is nothing else to do at the moment.",
                onlySendOnce = true,
            ) else ErrorManager.logErrorWithData(
                Exception("miningEventData.success = false"),
                "Failed to load Mining Event data!",
                "cause" to miningEventData.cause,
                "receivedData" to receivedData,
            )
            return
        }

        val data = miningEventData.data ?: run {
            apiErrorCount++
            canRequestAt = SimpleTimeMark.now() + 20.minutes
            ErrorManager.logErrorStateWithData(
                "Mining Event Tracker received incomplete data!",
                "miningEventData.data is null despite success = true",
                "receivedData" to receivedData,
            )
            return
        }
        apiErrorCount = 0
        canRequestAt = SimpleTimeMark.now() + data.updateIn.milliseconds
        MiningEventDisplay.updateData(data)
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.transform(29, "mining.miningEvent.showType") { element ->
            if (element.asString == "BOTH") JsonPrimitive("ALL") else element
        }
    }

    // ignoring mineshaft here is intentional
    fun isMiningIsland() = IslandType.DWARVEN_MINES.isInIsland() || IslandType.CRYSTAL_HOLLOWS.isInIsland()
}
