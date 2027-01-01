package at.hannibal2.skyhanni.features.combat.ghosttracker

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ItemAddManager
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.repo.GhostDropsJson
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.ItemAddEvent
import at.hannibal2.skyhanni.events.PurseChangeCause
import at.hannibal2.skyhanni.events.PurseChangeEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.events.SkillExpGainEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.item.ShardGainEvent
import at.hannibal2.skyhanni.events.skyblock.GraphAreaChangeEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.NumberUtil.formatLong
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.matchGroup
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSearchString
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import at.hannibal2.skyhanni.utils.tracker.ItemTrackerData
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyHanniItemTracker
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.Expose
import net.minecraft.network.chat.Component
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object GhostTracker {

    private val config get() = SkyHanniMod.feature.combat.ghostCounter

    private val storage get() = ProfileStorageData.profileSpecific?.ghostStorage

    private var currentBestiaryKills: Long
        get() = storage?.bestiaryKills ?: 0
        set(value) {
            storage?.bestiaryKills = value
        }

    private val isMaxBestiary get() = currentBestiaryKills >= MAX_BESTIARY_KILLS
    private var allowedDrops = emptySet<NeuInternalName>()
    private var allowedSackDrops = emptySet<NeuInternalName>()

    // TODO: in the future get from neu bestiary data
    private const val MAX_BESTIARY_KILLS = 100_000

    private var lastNoWidgetWarningTime = SimpleTimeMark.farPast()
    private var lastNoGhostBestiaryWidgetWarningTime = SimpleTimeMark.farPast()

    private var inArea: Boolean = false
    private var foundGhostBestiary: Boolean = false

    private val ghostShard = "ATTRIBUTE_SHARD_VEIL;1".toInternalName()

    private val tracker = SkyHanniItemTracker(
        "Ghost Tracker",
        ::Data,
        { it.ghostStorage.ghostTracker },
        drawDisplay = { drawDisplay(it) },
        trackerConfig = { config.perTrackerConfig }
    )

    data class Data(
        @Expose var kills: Long = 0L,
        @Expose var ghostsSinceSorrow: Long = 0L,
        @Expose var maxKillCombo: Long = 0L,
        // TODO rename to combatXPGained
        @Expose var combatXpGained: Long = 0L,
        @Expose var totalMagicFind: Long = 0L,
        @Expose var totalMagicFindKills: Long = 0L,
    ) : ItemTrackerData<SessionUptime.Normal>(SessionUptime.Normal::class) {
        override fun getDescription(timesGained: Long): List<String> {
            val percentage = timesGained.toDouble() / kills
            val perKill = percentage.coerceAtMost(1.0).formatPercentage()

            return listOf(
                "§7Dropped §e${timesGained.addSeparators()} §7times.",
                "§7Your drop chance per kill: §c$perKill",
            )
        }

        override fun getCoinName(item: TrackedItem) = "§6Dropped Coins"

        override fun getCoinDescription(item: TrackedItem): List<String> {
            val coinsFormat = item.totalAmount.shortFormat()
            return listOf(
                "§7Killing ghosts gives you coins (more with scavenger).",
                "§7You got §6$coinsFormat coins §7that way.",
            )
        }
    }

    private val patternGroup = RepoPattern.group("combat.ghosttracker")

    /**
     * REGEX-TEST: RARE DROP! Sorrow (+210%  Magic Find)
     * REGEX-TEST: RARE DROP! Sorrow (+210  Magic Find)
     * REGEX-TEST: RARE DROP! Sorrow (+183 Magic Find)
     * REGEX-TEST: RARE DROP! Plasma (+183 Magic Find)
     */
    private val itemDropPattern by patternGroup.pattern(
        "itemdrop.colorless",
        "RARE DROP! (?<item>.+) \\(\\+(?<mf>\\d+)%? ?${SkyblockStat.MAGIC_FIND.hypixelIcon} Magic Find\\)",
    )

    /**
     * REGEX-TEST: Your Kill Combo has expired! You reached a 32 Kill Combo!
     * REGEX-TEST: Your Kill Combo has expired! You reached a 1,187 Kill Combo!
     */
    private val killComboEndPattern by patternGroup.pattern(
        "killcombo.end.colorless",
        "Your Kill Combo has expired! You reached a (?<kill>[\\d,.]+) Kill Combo!",
    )

    /**
     * REGEX-TEST: The ghost's death materialized 1,000,000 coins from the mists!
     */
    private val bagOfCashPattern by patternGroup.pattern(
        "bagofcash.colorless",
        "The ghost's death materialized 1,000,000 coins from the mists!",
    )

    /**
     * WRAPPED-REGEX-TEST: " Ghost 21: 29,614/40,000"
     * WRAPPED-REGEX-TEST: " Ghost 15: 12,449/12,500"
     */
    private val bestiaryTablistPattern by patternGroup.pattern(
        "tablist.bestiary-no-color",
        "\\s*Ghost (?<level>\\d+|[XVI]+): (?<kills>[\\d,.]+)\\/(?<killsToNext>[\\d,.]+)",
    )

    /**
     * WRAPPED-REGEX-TEST: " Ghost 25: MAX"
     */
    private val maxBestiaryTablistPattern by patternGroup.pattern(
        "tablist.bestiarymax-no-color",
        "\\s*Ghost (?<level>\\d+|[XVI]+): MAX",
    )

    private val SORROW = "SORROW".toInternalName()

    private fun drawDisplay(data: Data): List<Searchable> = buildList {
        addSearchString("§e§lGhost Profit Tracker")
        val profit = tracker.drawItems(data, { true }, this)
        config.ghostTrackerText.forEach { line ->
            addSearchString(line.line(data))
        }

        val uptime = data::getTotalUptime
        addAll(tracker.addTotalProfit(profit, data.kills, "kill", uptime, "Kills"))
    }

    @HandleEvent
    private fun onSkillExp(event: SkillExpGainEvent) {
        if (!inArea) return
        if (event.gained > 10_000) return
        tracker.modify {
            it.combatXpGained += event.gained.toLong()
        }
    }

    private val noWidgetReminder = ScheduledTask("ghost tracker bestiary widget") {
        lastNoWidgetWarningTime = SimpleTimeMark.now()
        ChatUtils.clickableChat(
            "§cYou do not have the Bestiary Tab Widget enabled! Ghost Tracker needs this information to work properly.",
            onClick = HypixelCommands::widget,
            "§eClick to run /widget!",
            replaceSameMessage = true,
        )
        scheduleWidgetReminder()
    }

    private val noGhostBestiaryReminder = ScheduledTask("ghost tracker ghost bestiary") {
        lastNoGhostBestiaryWidgetWarningTime = SimpleTimeMark.now()
        ChatUtils.clickableChat(
            "§cGhost Bestiary not found in Bestiary Tab Widget! Ghost Tracker needs this information to work properly.",
            onClick = HypixelCommands::widget,
            "§eClick to run /widget!",
            replaceSameMessage = true,
        )
        scheduleWidgetReminder()
    }

    private fun scheduleWidgetReminder() {
        noWidgetReminder.cancel()
        noGhostBestiaryReminder.cancel()
        when {
            !isEnabled() -> return
            !TabWidget.BESTIARY.isActive -> noWidgetReminder.schedule(lastNoWidgetWarningTime + 1.minutes)
            !foundGhostBestiary -> noGhostBestiaryReminder.schedule(lastNoGhostBestiaryWidgetWarningTime + 1.minutes)
        }
    }

    @HandleEvent
    private fun onSackChange(event: SackChangeEvent) {
        if (!inArea || !ProfileStorageData.loaded) return

        val allowedChanges = event.sackChanges.filter {
            it.internalName in allowedSackDrops && it.delta > 0
        }

        tracker.modify { storage ->
            allowedChanges.forEach { sackChange ->
                storage.addItem(sackChange.internalName, sackChange.delta, false)
            }
        }
    }

    @HandleEvent
    private fun onShard(event: ShardGainEvent) {
        if (event.shardInternalName != ghostShard) return
        tracker.addItem(ghostShard, event.amount, false)
    }

    @HandleEvent
    private fun onItemAdd(event: ItemAddEvent) {
        if (!inArea || event.source != ItemAddManager.Source.COMMAND) return

        tracker.addItem(event.internalName, event.amount, command = true)
    }

    @HandleEvent
    private fun onPurseChange(event: PurseChangeEvent) {
        if (!inArea) return
        if (event.reason != PurseChangeCause.GAIN_MOB_KILL) return
        if (event.coins !in 200.0..15_000.0) return
        tracker.addCoins(event.coins.toInt(), false)
    }

    @HandleEvent
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!inArea) return
        itemDropPattern.matchMatcher(event.cleanMessage) {
            val internalName = NeuInternalName.fromItemNameOrNull(group("item")) ?: return
            val mf = group("mf").formatInt()
            if (internalName !in allowedDrops) return

            tracker.addItem(internalName, 1, false)
            tracker.modify {
                it.totalMagicFind += mf
                it.totalMagicFindKills++

                if (internalName == SORROW) {
                    it.ghostsSinceSorrow = 0
                }
            }
            return
        }
        killComboEndPattern.matchMatcher(event.cleanMessage) {
            val kill = group("kill").formatLong()
            tracker.modify {
                it.maxKillCombo = kill.coerceAtLeast(it.maxKillCombo)
            }
            return
        }
        if (bagOfCashPattern.matches(event.cleanMessage)) {
            tracker.addCoins(1_000_000, false)
            return
        }
    }

    private fun parseBestiaryWidget(lines: List<Component>) {
        foundGhostBestiary = false
        for (line in lines) {
            if (maxBestiaryTablistPattern.matches(line)) {
                currentBestiaryKills = MAX_BESTIARY_KILLS.toLong()
                foundGhostBestiary = true
                return
            }

            val kills = bestiaryTablistPattern.matchGroup(line, "kills")?.string?.formatLong() ?: continue
            foundGhostBestiary = true
            if (kills <= currentBestiaryKills) return
            val difference = kills - currentBestiaryKills

            if (difference > 50) {
                currentBestiaryKills = kills
                return
            }

            currentBestiaryKills = kills

            tracker.modify {
                it.kills += difference
                it.ghostsSinceSorrow += difference
            }
        }
    }

    @HandleEvent
    private fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (!event.isWidget(TabWidget.BESTIARY)) return
        if (!isMaxBestiary && inArea) parseBestiaryWidget(event.lines)
        scheduleWidgetReminder()
    }

    init {
        tracker.initRenderer({ config.position }) { isEnabled() }
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val ghostDropsConstant = event.getConstant<GhostDropsJson>("GhostDrops")
        allowedDrops = ghostDropsConstant.ghostDrops
        allowedSackDrops = ghostDropsConstant.sacksDrops
    }

    @HandleEvent
    private fun onAreaChange(event: GraphAreaChangeEvent) {
        inArea = event.area == "The Mist" && IslandType.DWARVEN_MINES.isInIsland()
        if (inArea) parseBestiaryWidget(TabWidget.BESTIARY.lines)
        scheduleWidgetReminder()
    }

    @HandleEvent
    private fun onIslandChange(event: IslandChangeEvent) {
        if (event.newIsland == IslandType.DWARVEN_MINES) {
            tracker.firstUpdate()
        }
    }

    private fun getAverageMagicFind(mf: Long, kills: Long) =
        if (mf == 0L || kills == 0L) 0.0 else mf / (kills).toDouble()

    private fun isEnabled() = inArea && config.enabled.get()

    enum class GhostTrackerLines(private val display: String, val line: Data.() -> String) {
        KILLS(
            "§7Kills: §e7,813",
            { "§7Kills: §e${kills.addSeparators()}" },
        ),
        GHOSTS_SINCE_SORROW(
            "§7Ghosts Since Sorrow: §e71",
            { "§7Ghosts Since Sorrow: §e${ghostsSinceSorrow.addSeparators()}" },
        ),
        MAX_KILL_COMBO(
            "§7Max Kill Combo: §e681",
            { "§7Max Kill Combo: §e${maxKillCombo.addSeparators()}" },
        ),
        COMBAT_XP_GAINED(
            "§7Combat XP Gained: §e4,687,800",
            { "§7Combat XP Gained: §e${combatXpGained.addSeparators()}" },
        ),
        AVERAGE_MAGIC_FIND(
            "§7Average Magic Find: §b278.9",
            { "§7Average Magic Find: §e${getAverageMagicFind(totalMagicFind, totalMagicFindKills).roundTo(1)}" },
        ),
        BESTIARY_KILLS(
            "§7Bestiary Kills: §e 71,893",
            {
                val kills = if (currentBestiaryKills >= MAX_BESTIARY_KILLS) "MAX" else currentBestiaryKills.addSeparators()
                "§7Bestiary Kills: §e$kills"
            },
        ),
        ;

        override fun toString(): String = display
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.enabled.onToggle(::scheduleWidgetReminder)
        val storage = storage ?: return
        if (storage.migratedTotalKills) return
        tracker.modify {
            it.totalMagicFindKills = it.items.values.sumOf { item -> item.timesGained }
        }
        storage.migratedTotalKills = true
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetghosttracker") {
            description = "Resets the Ghost Profit Tracker"
            category = CommandCategory.USERS_RESET
            simpleCallback { tracker.resetCommand() }
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {

        fun migrateItem(oldData: JsonElement): JsonElement {
            val oldAmount = oldData.asInt
            return JsonObject().apply {
                addProperty("timesGained", oldAmount)
                addProperty("totalAmount", oldAmount)
                addProperty("hidden", false)
            }
        }

        val oldPrefix = "#profile.ghostCounter"
        val newPrefix = "#profile.ghostStorage.ghostTracker"

        event.move(67, "$oldPrefix.data.KILLS", "$newPrefix.kills")
        event.move(67, "$oldPrefix.data.GHOSTSINCESORROW", "$newPrefix.ghostsSinceSorrow")
        event.move(67, "$oldPrefix.data.MAXKILLCOMBO", "$newPrefix.maxKillCombo")
        event.move(67, "$oldPrefix.data.SKILLXPGAINED", "$newPrefix.combatXpGained")
        event.move(67, "$oldPrefix.totalMF", "$newPrefix.totalMagicFind")

        event.move(67, "$oldPrefix.data.SORROWCOUNT", "$newPrefix.items.SORROW", ::migrateItem)
        event.move(67, "$oldPrefix.data.PLASMACOUNT", "$newPrefix.items.PLASMA", ::migrateItem)
        event.move(67, "$oldPrefix.data.VOLTACOUNT", "$newPrefix.items.VOLTA", ::migrateItem)
        event.move(67, "$oldPrefix.data.GHOSTLYBOOTS", "$newPrefix.items.GHOST_BOOTS", ::migrateItem)
    }
}
