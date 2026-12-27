package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.data.ElectionCandidate.Companion.getMayorFromPerk
import at.hannibal2.skyhanni.data.ElectionCandidate.Companion.setAssumeMayorJson
import at.hannibal2.skyhanni.data.Perk.Companion.getPerkFromName
import at.hannibal2.skyhanni.data.jsonobjects.other.MayorCandidate
import at.hannibal2.skyhanni.data.jsonobjects.other.MayorElection
import at.hannibal2.skyhanni.data.jsonobjects.other.MayorJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.ForcedRepoPerksJson
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.MayorChangeEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.fame.ReminderUtils
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockTime.Companion.SKYBLOCK_YEAR_MILLIS
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.api.ApiStaticGetPath
import at.hannibal2.skyhanni.utils.api.ApiUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.nextAfter
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.put
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.json.fromJson
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object ElectionApi {
    private val config get() = SkyHanniMod.feature.dev.debug
    private val assumeMayorConfig get() = config.assumeMayor

    private val patternGroup = RepoPattern.group("mayorapi")

    /**
     * REGEX-TEST: Schedules an extra §bFishing Festival §7event during the year.
     */
    val foxyExtraEventPattern by patternGroup.pattern(
        "foxy.extraevent",
        "Schedules an extra §.(?<event>.*) §.event during the year\\.",
    )

    /**
     * REGEX-TEST: The election room is now closed. Clerk Seraphine is doing a final count of the votes...
     */
    private val electionOverPattern by patternGroup.pattern(
        "election.over",
        "§eThe election room is now closed\\. Clerk Seraphine is doing a final count of the votes\\.\\.\\.",
    )

    /**
     * REGEX-TEST: §dMayor Jerry
     * REGEX-TEST: §cMayor Aatrox
     */
    private val mayorHeadPattern by patternGroup.pattern(
        "mayor.head",
        "§.Mayor (?<name>.*)",
    )

    /**
     * REGEX-TEST: §9Perkpocalypse Perks:
     */
    private val perkpocalypsePerksPattern by patternGroup.pattern(
        "perkpocalypse",
        "§9Perkpocalypse Perks:",
    )

    /**
     * Current mayor on the main server. Mayor and perks set from the Hypixel Election API.
     *
     * Custom Setter: Overridden with max-perk assumed mayor if option enabled.
     */
    var currentMayor: ElectionCandidate? = null
        private set(value) {
            field = if (shouldAssumeMayor()) assumeMayorConfig.get().addAllPerks() else value
        }
    var currentMinister: ElectionCandidate? = null
        private set
    private var lastMayor: ElectionCandidate? = null
    var jerryExtraMayor: Pair<ElectionCandidate?, SimpleTimeMark> = null to SimpleTimeMark.farPast()
        private set
    private var lastJerryExtraMayorReminder = SimpleTimeMark.farPast()

    private var lastUpdate = SimpleTimeMark.farPast()

    var rawMayorData: MayorJson? = null
        private set
    private var candidates = emptyMap<Int, MayorCandidate>()

    var nextMayorTimestamp = SimpleTimeMark.farPast()
        private set

    private const val ELECTION_END_MONTH = 3 // Late Spring
    private const val ELECTION_END_DAY = 27

    val hypixelElectionApiStatic = ApiStaticGetPath(
        "https://api.hypixel.net/v2/resources/skyblock/election",
        "Hypixel Election API",
    )

    /**
     * @param input: The name of the mayor
     * @return: The NotEnoughUpdates color of the mayor; If no mayor was found, it will return "§c"
     */
    fun mayorNameToColorCode(input: String): String = ElectionCandidate.getMayorFromName(input)?.color ?: "§c"

    /**
     * @param input: The name of the mayor
     * @return: The NotEnoughUpdates color of the mayor with the name of the mayor; If no mayor was found, it will return "§c[input]"
     */
    fun mayorNameWithColorCode(input: String) = mayorNameToColorCode(input) + input

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!SkyBlockUtils.onHypixel) return
        if (event.repeatSeconds(2)) {
            checkHypixelApi()
            getTimeTillNextMayor()
        }

        @Suppress("InSkyBlockEarlyReturn")
        if (!SkyBlockUtils.inSkyBlock) return
        if (!ElectionCandidate.JERRY.isActive()) return
        if (jerryExtraMayor.first != null && jerryExtraMayor.second.isInPast()) {
            jerryExtraMayor = null to SimpleTimeMark.farPast()
            lastJerryExtraMayorReminder = SimpleTimeMark.now()

            ChatUtils.clickableChat(
                "The Perkpocalypse Mayor has expired! Click here to update the new temporary Mayor.",
                onClick = { HypixelCommands.calendar() },
            )
        }
        val misc = SkyHanniMod.feature.misc
        if (jerryExtraMayor.first == null && misc.unknownPerkpocalypseMayorWarning) {
            if (lastJerryExtraMayorReminder.passedSince() < 5.minutes) return
            if (ReminderUtils.isBusy()) return
            lastJerryExtraMayorReminder = SimpleTimeMark.now()
            ChatUtils.clickableChat(
                "The Perkpocalypse Mayor is not known! Click here to update the temporary Mayor.",
                onClick = { HypixelCommands.calendar() },
                replaceSameMessage = true,
            )
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (electionOverPattern.matches(event.message)) {
            lastMayor = currentMayor
            currentMayor = ElectionCandidate.UNKNOWN
            currentMinister = null
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!CalendarApi.inMainCalendar) return

        val stack: SafeItemStack = event.inventoryItems.values.firstOrNull {
            mayorHeadPattern.matchMatcher(it.hoverName.formattedTextCompatLeadingWhiteLessResets()) {
                group("name") == "Jerry"
            } ?: false
        } ?: return

        val perk = stack.getLore().nextAfter({ perkpocalypsePerksPattern.matches(it) }, 2) ?: return
        // This is the first Perk of the Perkpocalypse Mayor
        val jerryMayor = getMayorFromPerk(getPerkFromName(perk.removeColor()) ?: return)?.addAllPerks() ?: return

        val lastMayorTimestamp = nextMayorTimestamp - SKYBLOCK_YEAR_MILLIS.milliseconds

        val expireTime = (1..21)
            .map { lastMayorTimestamp + (6.hours * it) }
            .firstOrNull { it.isInFuture() }
            ?.coerceAtMost(nextMayorTimestamp) ?: return

        ChatUtils.debug("Jerry Mayor found: ${jerryMayor.name} expiring at: ${expireTime.timeUntil()}")

        jerryExtraMayor = jerryMayor to expireTime
    }

    fun SkyBlockTime.getElectionYear(): Int {
        var mayorYear = year

        // Check if this year's election has not happened yet
        if (month < ELECTION_END_MONTH || (day < ELECTION_END_DAY && month == ELECTION_END_MONTH)) {
            // If so, the current mayor is still from last year's election
            mayorYear--
        }
        return mayorYear
    }

    private fun calculateNextMayorTime(): SimpleTimeMark {
        val now = SkyBlockTime.now()

        return SkyBlockTime(now.getElectionYear() + 1, ELECTION_END_MONTH, day = ELECTION_END_DAY).toTimeMark()
    }

    private fun getTimeTillNextMayor() {
        nextMayorTimestamp = calculateNextMayorTime()
    }

    private fun checkHypixelApi(forceReload: Boolean = false) {
        if (!forceReload) {
            if (currentMayor == ElectionCandidate.UNKNOWN) {
                if (lastUpdate.passedSince() < 1.minutes) return
            } else {
                if (lastUpdate.passedSince() < 20.minutes) return
            }
        }
        lastUpdate = SimpleTimeMark.now()
        if (assumeMayorConfig.get() != ElectionCandidate.DISABLED) return

        SkyHanniMod.launchIOCoroutine("election api fetch", timeout = 1.minutes) {
            val [_, jsonObject] = ApiUtils.getJsonResponse(hypixelElectionApiStatic).assertSuccessWithData() ?: return@launchIOCoroutine
            rawMayorData = ConfigManager.gson.fromJson<MayorJson>(jsonObject)
            val data = rawMayorData ?: return@launchIOCoroutine
            val mayor = data.mayor ?: error("mayor is null")
            val election = mayor.election ?: error("election is null")
            val map = mutableMapOf<Int, MayorCandidate>()
            map put election.getPairs()
            data.current?.let {
                map put data.current.getPairs()
            }
            candidates = map

            val currentMayorName = mayor.name
            if (lastMayor?.name != currentMayorName) {
                Perk.resetPerks()
                val oldMayor = currentMayor
                currentMayor = setAssumeMayorJson(currentMayorName, mayor.perks)
                currentMinister = mayor.minister?.let { setAssumeMayorJson(it.name, listOfNotNull(it.perk)) }
                MayorChangeEvent(oldMayor, currentMayor).post()
            }
        }
    }

    private fun MayorElection.getPairs() = year + 1 to candidates.bestCandidate()

    private fun List<MayorCandidate>.bestCandidate() = maxBy { it.votes }

    private fun shouldAssumeMayor() = assumeMayorConfig.get() != ElectionCandidate.DISABLED

    @HandleEvent
    fun onConfigLoad(event: ConfigLoadEvent) {
        if (event.firstLoad && config.disableAssumeMayor) {
            assumeMayorConfig.set(ElectionCandidate.DISABLED)
        }
        if (shouldAssumeMayor()) currentMayor = assumeMayorConfig.get().addAllPerks()
        assumeMayorConfig.onToggle {
            val mayor = assumeMayorConfig.get()
            for (perk in Perk.entries) {
                perk.isActive = false
            }

            val oldMayor = currentMayor
            if (!shouldAssumeMayor()) {
                checkHypixelApi(forceReload = true)
            } else {
                currentMayor = mayor.addAllPerks()
                MayorChangeEvent(oldMayor, currentMayor, debug = true).post()
            }
        }
    }

    @HandleEvent
    fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Mayor Election")

        val assumeMayor = assumeMayorConfig.get()

        val list = buildList {
            add("Current Mayor: ${currentMayor?.name ?: "Unknown"}")
            add("Active Perks: ${currentMayor?.activePerks}")
            add("Last Update: ${lastUpdate.formattedDate("EEEE, MMM d h:mm a")} (${lastUpdate.passedSince()} ago)")
            add("Time Till Next Mayor: ${nextMayorTimestamp.timeUntil()}")
            add("Current Minister: ${currentMinister?.name ?: "Unknown"}")
            add("Current Minister Perk: ${currentMinister?.activePerks}")
            if (jerryExtraMayor.first != null) {
                add("Jerry Mayor: ${jerryExtraMayor.first?.name} expiring at: ${jerryExtraMayor.second.timeUntil()}")
            }
            add("assumeMayor: $assumeMayor")
        }

        if (currentMayor == null || currentMayor == ElectionCandidate.UNKNOWN || assumeMayor != ElectionCandidate.DISABLED) {
            event.addData(list)
        } else {
            event.addIrrelevant(list)
        }

    }

    val isDerpy get() = Perk.DOUBLE_MOBS_HP.isActive
    val isAura get() = Perk.WORK_HARDER.isActive

    fun Int.derpy(): Int {
        var health = this
        if (isDerpy) health /= 2
        if (isAura) health = (health / 11 * 10)
        return health
    }

    fun Int.ignoreDerpy(): Int {
        var health = this
        if (isDerpy) health *= 2
        if (isAura) health = (health * 1.1).toInt()
        return health
    }

    var repoPerks: List<Perk>? = null

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<ForcedRepoPerksJson>("misc/ForcedRepoPerks")
        repoPerks?.forEach { it.isActive = false }
        repoPerks = data.perks
        if (data.perks != null) {
            val mayor = currentMayor
            mayor?.addAdditionalPerks(data.perks)
            currentMayor = mayor
        }
    }

    fun getAllActivePerks(
        includeMayor: Boolean = true,
        includeMinister: Boolean = true,
        includeRepoPerk: Boolean = true,
    ): List<Perk> = buildList {
        if (includeMayor) addAll(currentMayor?.activePerks.orEmpty())
        if (includeMinister) addAll(currentMinister?.activePerks.orEmpty())
        if (includeRepoPerk) addAll(repoPerks.orEmpty())
    }
}
