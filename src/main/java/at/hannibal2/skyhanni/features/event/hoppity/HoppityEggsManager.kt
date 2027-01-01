package at.hannibal2.skyhanni.features.event.hoppity

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.hoppity.EggFoundEvent
import at.hannibal2.skyhanni.events.hoppity.EggSpawnedEvent
import at.hannibal2.skyhanni.features.event.hoppity.HoppityEggType.Companion.getEggType
import at.hannibal2.skyhanni.features.event.hoppity.HoppityEggType.Companion.resettingEntries
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary
import at.hannibal2.skyhanni.features.fame.ReminderUtils
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.now
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object HoppityEggsManager {

    val config get() = SkyHanniMod.feature.event.hoppityEggs
    private val chatConfig get() = config.chat
    private val unclaimedEggsConfig get() = config.unclaimedEggs
    private val waypointsConfig get() = config.waypoints
    private val profileStorage get() = ProfileStorageData.profileSpecific?.chocolateFactory
    private val nextEggMessageId = ChatUtils.getUniqueMessageId()
    private val nextHuntMessageId = ChatUtils.getUniqueMessageId()

    // <editor-fold desc="Patterns">
    /**
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§9Chocolate Lunch Egg §r§don a ledge next to the stairs up§r§d!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§aChocolate Dinner Egg §r§dbehind Emissary Sisko§r§d!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§9Chocolate Lunch Egg §r§dnear the Diamond Essence Shop§r§d!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§6Chocolate Brunch Egg §r§don a lower platform§r§d!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§9Chocolate Déjeuner Egg §r§don the arms of the Amethyst statue§r§d!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§aChocolate Supper Egg §r§dunderneath the stairwell§r§d!
     */
    val eggFoundPattern by CFApi.patternGroup.pattern(
        "egg.found",
        "§d§lHOPPITY'S HUNT §r§dYou found a §r§.Chocolate (?<meal>[\\wé]+) Egg §r§d(?<note>.*)§r§d!",
    )

    /**
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dYou found a §r§cHitman Egg§r§d!
     */
    val hitmanEggFoundPattern by CFApi.patternGroup.pattern(
        "egg.found.hitman",
        "§d§lHOPPITY'S HUNT §r§dYou found a (?:§.)+Hitman Egg(?:§.)+!",
    )

    /**
     * REGEX-TEST: §aYou bought §r§9Casanova §r§afor §r§6970,000 Coins§r§a!
     * REGEX-TEST: §aYou bought §r§fHeidie §r§afor §r§6194,000 Coins§r§a!
     * REGEX-TEST: §aYou bought §r§aBubbles§r§a!
     */
    val eggBoughtPattern by CFApi.patternGroup.pattern(
        "egg.bought",
        "§aYou bought §r(?<rabbitname>.*?)(?: §r§afor §r§6(?<cost>[\\d,]*) Coins)?§r§a!",
    )

    /**
     * REGEX-TEST: §D§LHOPPITY'S HUNT §7You found §fArnie §7(§F§LCOMMON§7)!
     * REGEX-TEST: §D§LHOPPITY'S HUNT §7You found §aPenelope §7(§A§LUNCOMMON§7)!
     * REGEX-TEST: §D§LHOPPITY'S HUNT §7You found §6Solomon §7(§6§LLEGENDARY§7)!
     */
    val rabbitFoundPattern by CFApi.patternGroup.pattern(
        "rabbit.found",
        "§D§LHOPPITY'S HUNT §7You found (?<name>.*) §7\\(§.§L(?<rarity>.*)§7\\)!",
    )

    /**
     * REGEX-TEST: §d§lNEW RABBIT! §6+2 Chocolate §7and §6+0.003x Chocolate §7per second!
     * REGEX-TEST: §d§lNEW RABBIT! §6+0.02x Chocolate §7per second!
     * REGEX-TEST: §d§lNEW RABBIT! §7Your §dTime Tower §7charge time is now §a7h§7!
     */
    val newRabbitFound by CFApi.patternGroup.pattern(
        "rabbit.found.new",
        "§d§lNEW RABBIT! (?:(?:§6\\+(?<chocolate>.*) Chocolate §7and )?§6\\+(?<perSecond>.*)x Chocolate §7per second!|(?<other>.*))",
    )

    /**
     * REGEX-TEST: §7§lDUPLICATE RABBIT! §6+6,759,912 Chocolate
     */
    val duplicateRabbitFound by CFApi.patternGroup.pattern(
        "rabbit.duplicate",
        "§7§lDUPLICATE RABBIT! §6\\+(?<amount>[\\d,]+) Chocolate",
    )

    /**
     * REGEX-TEST: [NPC] Hoppity: Simply exquisite! I don't think I'll ever get tired of chocolate.
     */
    val hoppityVisitorAccepted by CFApi.patternGroup.pattern(
        "hoppity.visitor.accepted",
        "\\[NPC\\] Hoppity: Simply exquisite.+"
    )

    private val noEggsLeftPattern by CFApi.patternGroup.pattern(
        "egg.noneleft",
        "§cThere are no hidden Chocolate Rabbit Eggs nearby! Try again later!",
    )

    /**
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dA §r§9Chocolate Lunch Egg §r§dhas appeared!
     * REGEX-TEST: §d§lHOPPITY'S HUNT §r§dA §r§aChocolate Déjeune Egg §r§dhas appeared!
     */
    private val eggSpawnedPattern by CFApi.patternGroup.pattern(
        "egg.spawned",
        "§d§lHOPPITY'S HUNT §r§dA §r§.Chocolate (?<meal>[\\wé]+) Egg §r§dhas appeared!",
    )

    /**
     * REGEX-TEST: §cYou have already collected this Chocolate Breakfast Egg§r§c! Try again when it respawns!
     * REGEX-TEST: §cYou have already collected this Chocolate Déjeune Egg§r§c! Try again when it respawns!
     */
    private val eggAlreadyCollectedPattern by CFApi.patternGroup.pattern(
        "egg.alreadycollected",
        "§cYou have already collected this Chocolate (?<meal>[\\wé]+) Egg§r§c! Try again when it respawns!",
    )
    private val hoppityEventNotOn by CFApi.patternGroup.pattern(
        "egg.notevent",
        "§cThis only works during Hoppity's Hunt!",
    )
    // </editor-fold>

    private var lastMeal: HoppityEggType? = null
    private var lastNote: String? = null

    // Prevents warnings from firing on unknown startup state before any claim or observed rollover.
    private var warningActive = false
    private var lastWarnTime = SimpleTimeMark.farPast()
    private val observedSpawnedEggs = mutableSetOf<HoppityEggType>()

    private var latestWaypointOnclick: () -> Unit = {}
    private var syncedFromConfig: Boolean = false

    private val spawnTask = ScheduledTask("hoppity egg spawn") { checkSpawned() }
    private val warnTask = ScheduledTask("hoppity egg warning") { warn() }

    private fun scheduleWarning() = warnTask.schedule(lastWarnTime + 1.minutes)

    @HandleEvent
    private fun onConfigLoad() {
        with(unclaimedEggsConfig) {
            ConditionalUtils.onToggle(warningsEnabled, warnWhileBusy, showOutsideSkyblock, observer = ::scheduleWarning)
        }
        spawnTask.schedule(SimpleTimeMark.farPast())
        scheduleWarning()
    }

    @HandleEvent
    private fun onIslandJoin() = scheduleWarning()

    @HandleEvent
    private fun onBusyEnd() = scheduleWarning()

    @HandleEvent
    private fun onProfileJoin() {
        warningActive = false
        lastWarnTime = SimpleTimeMark.farPast()
        observedSpawnedEggs.clear()
        if (!HoppityApi.isHoppityEvent()) return
        resettingEntries.forEach {
            val lastFound = profileStorage?.mealLastFound?.get(it) ?: SimpleTimeMark.farFuture()
            if (lastFound.isInPast()) it.markClaimed(lastFound)

            val nextSpawn = profileStorage?.mealNextSpawn?.get(it) ?: SimpleTimeMark.farFuture()
            if (nextSpawn.isInPast() && it.hasRemainingSpawns() && !it.hasNotFirstSpawnedYet()) markObservedSpawned(it)
        }
        scheduleWarning()
    }

    @HandleEvent
    fun onEggSpawned(event: EggSpawnedEvent) {
        if (!HoppityEggType.allEggsUnclaimed()) warningActive = true
        markObservedSpawned(event.eggType, setLastReset = true)
        scheduleWarning()
    }

    @HandleEvent
    fun onWorldChange() {
        lastMeal = null
        lastNote = null
        syncFromConfig()
    }

    private fun syncFromConfig() {
        if (syncedFromConfig) return
        profileStorage?.mealNextSpawn?.filter {
            it.value.isInPast()
        }?.keys?.forEach {
            if (HoppityApi.isHoppityEvent()) markObservedSpawned(it)
        }
        syncedFromConfig = true
    }

    private fun markObservedSpawned(eggType: HoppityEggType, setLastReset: Boolean = false) {
        if (HoppityApi.isHoppityEvent() && eggType.isResetting) {
            observedSpawnedEggs.add(eggType)
        }
        eggType.markSpawned(setLastReset)
    }

    @HandleEvent
    fun onEggFound(event: EggFoundEvent) {
        if (!HoppityApi.isHoppityEvent() || !event.type.isResetting) return
        HoppityEggLocations.saveNearestEgg()
        event.type.markClaimed()
        lastMeal = event.type
        lastNote = event.note
    }

    private fun SkyHanniChatEvent.Allow.sendNextEggAvailable() {
        val nextEgg = HoppityEggType.resettingEntries.minByOrNull { it.timeUntil } ?: return
        val currentYear = SkyBlockTime.now().year
        val spawnedEggs = HoppityEventSummary.getSpawnedEggCounts(currentYear).sumAllValues().toInt()
        when (spawnedEggs) {
            279 -> sendNextHuntIn("No more eggs will spawn this event")
            else -> ChatUtils.chat("§eNext egg available in §b${nextEgg.timeUntil.format()}§e.", messageId = nextEggMessageId)
        }
        blockedReason = "hoppity_egg"
    }

    private fun SkyHanniChatEvent.Allow.sendNextHuntIn(
        reason: String = "Hoppity's Hunt is not active",
    ) {
        val currentYear = SkyBlockTime.now().year
        val timeUntil = SkyBlockTime(currentYear + 1).toTimeMark().timeUntil()
        ChatUtils.chat("§e$reason. The next Hoppity's Hunt is in §b${timeUntil.format()}§e.", messageId = nextHuntMessageId)
        blockedReason = "hoppity_egg"
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        hoppityEventNotOn.matchMatcher(event.message) {
            if (!chatConfig.eggLocatorTimeInChat) return@matchMatcher
            return event.sendNextHuntIn()
        }

        if (!HoppityApi.isHoppityEvent()) return

        noEggsLeftPattern.matchMatcher(event.message) {
            HoppityEggType.markAllFound()
            if (chatConfig.eggLocatorTimeInChat) event.sendNextEggAvailable()
            return
        }

        eggAlreadyCollectedPattern.matchMatcher(event.message) {
            getEggType(event).markClaimed()
            if (chatConfig.eggLocatorTimeInChat) event.sendNextEggAvailable()
            return
        }

        eggSpawnedPattern.matchMatcher(event.message) {
            EggSpawnedEvent(getEggType(event)).post()
            return
        }
    }

    fun getAndDisposeWaypointOnclick(): () -> Unit {
        val onClick = latestWaypointOnclick
        latestWaypointOnclick = {}
        return onClick
    }

    fun shareWaypointPrompt() {
        if (!waypointsConfig.shared) return
        val meal = lastMeal ?: return
        val note = lastNote ?: return
        lastMeal = null
        lastNote = null

        val currentLocation = LocationUtils.playerLocation()
        DelayedRun.runNextTick {
            latestWaypointOnclick = { HoppityEggsShared.shareNearbyEggLocation(currentLocation, meal, note) }
            if (chatConfig.compact) return@runNextTick
            ChatUtils.clickableChat(
                "Click here to share the location of this chocolate egg with the server!",
                onClick = latestWaypointOnclick,
                "§eClick to share!",
                expireAt = 30.seconds.fromNow(),
                oneTimeClick = true,
            )
            latestWaypointOnclick = {}
        }
    }

    private fun checkSpawned() {
        if (!SkyBlockUtils.onHypixel) return
        resettingEntries
            .filter { it.spawnedToday() && !it.alreadyResetToday() }
            .forEach { EggSpawnedEvent(it).post() }
        spawnTask.schedule(resettingEntries.minOf { it.timeUntil }.fromNow())
    }

    private fun canWarn() = isActive() &&
        HoppityEggType.allEggsUnclaimed() &&
        (warningActive || observedSpawnedEggs.containsAll(resettingEntries)) &&
        unclaimedEggsConfig.warningsEnabled.get() &&
        !SkyBlockUtils.isStrandedProfile &&
        (unclaimedEggsConfig.warnWhileBusy.get() || !ReminderUtils.isBusy())

    private val warpClickAction: Pair<() -> Unit, String>
        get() =
            if (SkyBlockUtils.inSkyBlock) {
                { HypixelCommands.warp(unclaimedEggsConfig.warpClickDestination) } to
                    "warp to ${unclaimedEggsConfig.warpClickDestination}".trim()
            } else {
                { HypixelCommands.skyblock() } to "join /skyblock!"
            }

    private fun warn() {
        if (!canWarn()) return
        lastWarnTime = now()
        scheduleWarning()
        val amount = HoppityEggType.resettingEntries.size
        val message = "All $amount Hoppity Eggs are ready to be found!"
        if (unclaimedEggsConfig.warpClickEnabled) {
            val [action, actionName] = warpClickAction
            ChatUtils.clickToActionOrDisable(
                message,
                unclaimedEggsConfig::warpClickEnabled,
                actionName = actionName,
                action = action,
            )
        } else ChatUtils.notifyOrDisable(message, unclaimedEggsConfig::warningsEnabled)
        TitleManager.sendTitle("§e$amount Hoppity Eggs!")
        SoundUtils.repeatSound(100, 10, SoundUtils.plingSound)
    }

    // <editor-fold desc="Mass Migration Map">
    private val massMigrationMap by lazy {
        mapOf(
            "waypoints" to "waypoints.enabled",
            "waypointsImmediately" to "waypoints.showImmediately",
            "waypointColor" to "waypoints.color",
            "showLine" to "waypoints.showLine",
            "showPathFinder" to "waypoints.showPathFinder",
            "showAllWaypoints" to "waypoints.showAll",
            "hideDuplicateWaypoints" to "waypoints.hideDuplicates",
            "sharedWaypoints" to "waypoints.shared",
            "highlightDuplicateEggLocations" to "waypoints.highlightDuplicates",
            "showNearbyDuplicates" to "waypoints.showNearbyDuplicates",
            "loadFromNeuPv" to "waypoints.loadFromNeuPv",

            "showClaimedEggs" to "unclaimedEggs.enabled",
            "position" to "unclaimedEggs.position",
            "unclaimedEggsOrder" to "unclaimeddEggs.displayOrder",
            "warnUnclaimedEggs" to "unclaimedEggs.warningsEnabled",
            "showCollectedLocationCount" to "unclaimedEggs.showCollectedLocationCount",
            "warpUnclaimedEggs" to "unclaimedEggs.warpClickEnabled",
            "warpDestination" to "unclaimedEggs.warpClickDestination",
            "showWhileBusy" to "unclaimedEggs.showWhileBusy",
            "warnWhileBusy" to "unclaimedEggs.warnWhileBusy",
            "showOutsideSkyblock" to "unclaimedEggs.showOutsideSkyblock",

            "timeInChat" to "chat.eggLocatorTimeInChat",
            "compactChat" to "chat.compact",
            "rarityInCompact" to "chat.rarityInCompact",
            "showDuplicateNumber" to "chat.showDuplicateNumber",
            "recolorTTChocolate" to "chat.recolorTTChocolate",
        )
    }
    // </editor-fold>

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(
            44,
            "event.chocolateFactory.highlightHoppityShop",
            "event.chocolateFactory.hoppityEggs.highlightHoppityShop",
        )
        event.move(44, "event.chocolateFactory.hoppityEggs", "event.hoppityEggs")
        event.move(50, "event.hoppityEggs.showDuringContest", "event.hoppityEggs.showWhileBusy")
        event.move(62, "event.hoppityEggs.uniquesWarpMenu", "event.hoppityEggs.warpMenu.enabled")
        event.move(62, "event.hoppityEggs.uniquesWarpMenuHideMax", "event.hoppityEggs.warpMenu.hideWhenMaxed")

        val baseConfig = "event.hoppityEggs"
        massMigrationMap.forEach { [oldKey, newKey] ->
            event.move(79, "$baseConfig.$oldKey", "$baseConfig.$newKey")
        }
    }

    fun isActive() = (SkyBlockUtils.inSkyBlock || (SkyBlockUtils.onHypixel && unclaimedEggsConfig.showOutsideSkyblock.get())) &&
        HoppityApi.isHoppityEvent()
}
