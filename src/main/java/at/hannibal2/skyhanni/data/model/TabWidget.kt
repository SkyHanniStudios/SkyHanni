package at.hannibal2.skyhanni.data.model

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.TabListUpdateEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.skyhannimodule.VirtualEnum
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.transformIf
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.VirtualEnumCompanion
import at.hannibal2.skyhanni.utils.VirtualEnumEntry
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.editCopy
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.network.chat.Component
import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.time.Duration.Companion.seconds

private val patternGroup by RepoPattern.exclusiveGroup("tab.widgetcomponent.enum")

/**
 * This class defines various widgets within the tab list, specifically focusing on the reading of the values.
 * Each enum value corresponds to a distinct widget in the tab list, ensuring no overlap between them.
 * The general info widget is broken up into multiple smaller ones.
 * The class facilitates access to the lines associated with each widget and triggers events when a widget undergoes changes or becomes invisible.
 */
@Suppress("Kdoc")
@VirtualEnum
enum class TabWidget(
    pattern0: String,
) {
    PLAYER_LIST(
        // language=RegExp
        "Players \\((?<amount>\\d+)\\)",
    ),

    /** This line holds no information, only here because every widget must be present */
    INFO(
        // language=RegExp
        "Info",
    ),
    AREA(
        // language=RegExp
        "(Area|Dungeon): (?<island>.*)",
    ),
    SERVER(
        // language=RegExp
        "Server: (?<serverid>.*)",
    ),
    GEMS(
        // language=RegExp
        "Gems: (?<gems>.*)",
    ),
    FAIRY_SOULS(
        // language=RegExp
        "Fairy Souls: (?<got>\\d+)\\/(?<max>\\d+)",
    ),
    PROFILE(
        // language=RegExp
        "Profile: (?<profile>[\\w\\s]+)(?:[ ♲Ⓑ☀]+)?",
    ),
    SB_LEVEL(
        // language=RegExp
        "SB Level: \\[(?<level>\\d+)\\] (?<xp>\\d+).*",
    ),
    BANK(
        // language=RegExp
        "Bank: (?<amount>[^§]+)(?: \\/ (?<personal>.*))?",
    ),
    INTEREST(
        // language=RegExp
        "Interest: (?<time>[^§]+)( \\((?<amount>[^)]+)\\))?",
    ),
    SOULFLOW(
        // language=RegExp
        "Soulflow: (?<amount>.*)",
    ),
    PET(
        // language=RegExp
        "Pet:",
    ),
    PET_TRAINING(
        // language=RegExp
        "Pet Training:",
    ),
    PET_SITTER(
        // language=RegExp
        "Kat: .*",
    ),
    FIRE_SALE(
        // language=RegExp
        "Fire Sales: .*",
    ),
    ELECTION(
        // language=RegExp
        "Election: (?<time>.*)",
    ),
    EVENT(
        // language=RegExp
        "Event: (?<event>.*)",
    ),
    SKILLS(
        // language=RegExp
        "Skills: ?(?<avg>[\\d.]*)",
    ),
    STATS(
        // language=RegExp
        "Stats:",
    ),
    GUESTS(
        // language=RegExp
        "Guests \\((?<amount>\\d+)\\)",
    ),
    COOP(
        // language=RegExp
        "Coop .*",
    ),
    ISLAND(
        // language=RegExp
        "Island",
    ),
    MINION(
        // language=RegExp
        "Minions: (?<used>\\d+)/(?<max>\\d+)",
    ),
    JERRY_ISLAND_CLOSING(
        // language=RegExp
        "Island closes in: (?<time>.*)",
    ),
    NORTH_STARS(
        // language=RegExp
        "North Stars: (?<amount>\\d+)",
    ),
    COLLECTION(
        // language=RegExp
        "Collection:",
    ),
    JACOB_CONTEST(
        // language=RegExp
        "Jacob's Contest:.*",
    ),
    SLAYER(
        // language=RegExp
        "Slayer:",
    ),
    DAILY_QUESTS(
        // language=RegExp
        "Daily Quests:",
    ),
    ACTIVE_EFFECTS(
        // language=RegExp
        "Active Effects: \\((?<amount>\\d+)\\)",
    ),
    BESTIARY(
        // language=RegExp
        "Bestiary:",
    ),
    ESSENCE(
        // language=RegExp
        "Essence:.*",
    ),
    FORGE(
        // language=RegExp
        "Forges:",
    ),
    TIMERS(
        // language=RegExp
        "Timers:",
    ),
    DUNGEON_STATS(
        // language=RegExp
        "Opened Rooms: (?<opend>\\d+)",
    ),
    PARTY(
        // language=RegExp
        "Party:.*",
    ),
    TRAPPER(
        // language=RegExp
        "Trapper:",
    ),
    COMMISSIONS(
        // language=RegExp
        "Commissions:",
    ),
    POWDER(
        // language=RegExp
        "Powders:",
    ),
    CRYSTAL(
        // language=RegExp
        "Crystals:",
    ),
    UNCLAIMED_CHESTS(
        // language=RegExp
        "Unclaimed chests: (?<amount>\\d+)",
    ),
    RAIN(
        // language=RegExp
        "(?<type>Thunder|Rain): (?<time>.*)",
    ),
    BROODMOTHER(
        // language=RegExp
        "Broodmother: (?<stage>.*)",
    ),
    EYES_PLACED(
        // language=RegExp
        "Eyes placed: (?<amount>\\d).*|Dragon spawned!|Egg respawning!",
    ),
    PROTECTOR(
        // language=RegExp
        "Protector: (?<time>.*)",
    ),
    DRAGON(
        // language=RegExp
        "Dragon: \\((?<type>[^)]*)\\)",
    ),
    VOLCANO(
        // language=RegExp
        "Volcano: (?<status>\\S+)",
    ),
    REPUTATION(
        // language=RegExp
        "(?<faction>Barbarian|Mage) Reputation:",
    ),
    FACTION_QUESTS(
        // language=RegExp
        "Faction Quests:",
    ),
    TROPHY_FISH(
        // language=RegExp
        "Trophy Fish:",
    ),
    RIFT_INFO(
        // language=RegExp
        "Good to know:",
    ),
    RIFT_SHEN(
        // language=RegExp
        "Shen: \\((?<time>[^)])\\)",
    ),
    RIFT_BARRY(
        // language=RegExp
        "Advertisement:",
    ),
    COMPOSTER(
        // language=RegExp
        "Composter:",
    ),
    GARDEN_LEVEL(
        // language=RegExp
        "Garden Level: (?<level>.*)",
    ),
    COPPER(
        // language=RegExp
        "Copper: (?<copper>.+)",
    ),
    SOWDUST(
        // language=RegExp
        "Sowdust: (?<sowdust>.+)",
    ),
    PESTS(
        // language=RegExp
        "Pests:",
    ),
    PEST_TRAPS(
        // language=RegExp
        "Pest Traps: (?<count>\\d+)\\/(?<max>\\d+)",
    ),
    /**
     * REGEX-TEST: Full Traps: #1, #2, #3
     * REGEX-TEST: Full Traps: #2, #3
     * REGEX-TEST: Full Traps: #3
     * REGEX-TEST: Full Traps: None
     */
    FULL_TRAPS(
        // language=RegExp
        "Full Traps: (?:None|(?<traps>#\\d(?:, #\\d(?:, #\\d)?)?))",
    ),
    /**
     * REGEX-TEST: No Bait: #1, #2, #3
     * REGEX-TEST: No Bait: #2, #3
     * REGEX-TEST: No Bait: #3
     * REGEX-TEST: No Bait: None
     */
    NO_BAIT(
        // language=RegExp
        "No Bait: (?:None|(?<traps>#\\d(?:, #\\d(?:, #\\d)?)?))"
    ),
    VISITORS(
        // language=RegExp
        "Visitors: \\((?<count>\\d+)\\)",
    ),
    CROP_MILESTONE(
        // language=RegExp
        "Crop Milestones:",
    ),
    PRIVATE_ISLAND_CRYSTALS(
        // language=RegExp
        "Crystals: (?<count>\\d+)",
    ),
    OLD_PET_SITTER(
        // language=RegExp
        "Pet Sitter:.*",
    ),
    DUNGEON_HUB_PROGRESS(
        // language=RegExp
        "Dungeons:",
    ),
    DUNGEON_PUZZLE(
        // language=RegExp
        "Puzzles: \\((?<amount>\\d+)\\)",
    ),
    DUNGEON_PARTY(
        // language=RegExp
        "Party \\((?<amount>\\d+)\\)",
    ),
    DUNGEON_PLAYER_STATS(
        // language=RegExp
        "Player Stats",
    ),
    DUNGEON_SKILLS_AND_STATS(
        // language=RegExp
        "Skills: \\w+ \\d+: [\\d.]+%",
    ),

    /** This line holds no information, only here because every widget must be present */
    DUNGEON_ACCOUNT_INFO_LINE(
        // language=RegExp
        "Account Info",
    ),
    DUNGEON_STATS_LINE(
        // language=RegExp
        "Dungeon Stats",
    ),
    FROZEN_CORPSES(
        // language=RegExp
        "Frozen Corpses:",
    ),
    SCRAP(
        // language=RegExp
        "Scrap: (?<amount>\\d)/\\d",
    ),
    EVENT_TRACKERS(
        // language=RegExp
        "Event Trackers:",
    ),
    AGATHA_CONTEST(
        // language=RegExp
        "Agatha's Contest:.*",
    ),
    MIRIA_CONTEST(
        // language=RegExp
        "Miria's Contest:.*",
    ),
    // TODO rename to FORAGING_BEACON
    MOONGLADE_BEACON(
        // language=RegExp
        "(?<beaconType>\\w+) Beacon: (?<stacks>\\d+) Stacks?",
    ),
    SALTS(
        // language=RegExp
        "Salts:",
    ),
    // TODO rename to WHISPERS
    FOREST_WHISPERS(
        // language=RegExp
        "(?<whisperType>\\w+) Whispers: (?<amount>.*)",
    ),
    SHARD_TRAPS(
        // language=RegExp
        "Shard Traps"
    ),
    STARBORN_TEMPLE(
        // language=RegExp
        "Starborn Temple:",
    ),
    PITY(
        // language=RegExp
        "Pity:",
    ),
    PICKAXE_COOLDOWN(
        // language=RegExp
        "Pickaxe Ability:",
    ),
    ;

    /** The pattern for the first line of the widget*/
    val pattern by patternGroup.pattern(name.replace("_", ".").lowercase(), "\\s*(?:$pattern0)")

    /** The current active information from tab list.
     *
     * When the widget isn't visible, it will be empty
     */
    var lines: List<Component> = emptyList()
        private set

    /** Both are inclusive */
    var boundary = -1 to -1
        private set

    /** Is this widget currently visible in the tab list */
    var isActive: Boolean = false
        private set

    /** Internal value for the checking to set [isActive] */
    private var gotChecked = false

    // Makes postNewEvent post even if the lines are unchanged, see forceUpdateWidget
    private var forceNextUpdate = false

    private var sendOnThisIsland = false

    /** A [matchMatcher] for the first line using the pattern from the widget*/
    inline fun <T> matchMatcherFirstLine(consumer: Matcher.() -> T) =
        if (isActive)
            pattern.matchMatcher(lines.first().string.removeColor(), consumer)
        else null

    private fun postNewEvent(lines: List<Component>) {
        // Prevent Post if lines are equal
        if (lines == this.lines && !forceNextUpdate) return
        forceNextUpdate = false
        this.lines = lines
        isActive = true
        WidgetUpdateEvent(Type.of(this), lines).post()
    }

    private fun postClearEvent() {
        lines = emptyList()
        WidgetUpdateEvent(Type.of(this), lines).post()
    }

    /** Update the state of the widget, posts the clear if [isActive] == true && [gotChecked] == false */
    private fun updateIsActive() {
        if (isActive == gotChecked) return
        isActive = gotChecked
        if (!gotChecked) {
            postClearEvent()
        }
    }

    @SkyHanniModule
    companion object {
        /** The index for the start of each Widget (inclusive) */
        private val separatorIndexes = mutableListOf<Pair<Int, TabWidget?>>()

        /** Patterns that where loaded from a future version*/
        private var extraPatterns: List<Pattern> = emptyList()

        private var sentSinceWorldChange = false

        init {
            entries.forEach { it.pattern }
        }

        private val FORCE_UPDATE_DELAY = 2.seconds
        private var lastTabComponents: List<Component> = emptyList()

        @HandleEvent(onlyOnSkyblock = true)
        private fun onSecondPassed(event: SecondPassedEvent) {
            if (sentSinceWorldChange) return
            if (SkyBlockUtils.lastWorldSwitch.passedSince() < FORCE_UPDATE_DELAY) return
            sentSinceWorldChange = true
            update(lastTabComponents)
            ChatUtils.debug("Forcefully Updated Widgets")
        }

        @HandleEvent(priority = HandleEvent.HIGH)
        private fun onTabListUpdate(event: TabListUpdateEvent) {
            if (!SkyBlockUtils.inSkyBlock) {
                if (separatorIndexes.isNotEmpty()) {
                    separatorIndexes.forEach { it.second?.updateIsActive() }
                    separatorIndexes.clear()
                }
                return
            }
            update(event.tabList)
        }

        // TODO remove this workaround once the WidgetUpdateEvent gets send when the tab list gets first loaded, as intended.
        @HandleEvent(priority = HandleEvent.HIGHEST)
        private fun onIslandChange(event: IslandChangeEvent) {
            for (widget in entries) {
                widget.sendOnThisIsland = false
            }

            DelayedRun.runDelayed(2.seconds) {
                TabWidget.reSendEvents()
                for (widget in entries) {
                    if (widget.isActive && !widget.sendOnThisIsland) {
                        WidgetUpdateEvent(Type.of(widget), widget.lines).post()
                    }
                }
            }
        }

        private fun update(newTablist: List<Component>) {
            lastTabComponents = filterTabList(newTablist)
            val tabList = lastTabComponents

            separatorIndexes.clear()

            tabList.forEachIndexed { index, component ->
                val match = entries.firstOrNull { it.pattern.matches(component) }
                    ?: if (extraPatterns.any { it.matches(component) }) null else return@forEachIndexed
                separatorIndexes.add(index to match)
            }
            separatorIndexes.add(tabList.size to null)

            val _ = separatorIndexes.zipWithNext { [firstIndex, widget], [secondIndex, _] ->
                widget?.boundary = firstIndex to secondIndex - 1
                widget?.gotChecked = true
                widget?.postNewEvent(tabList.subList(firstIndex, secondIndex).filter { it.string.isNotEmpty() })
            }

            entries.forEach { it.updateIsActive() }

            separatorIndexes.forEach {
                it.second?.gotChecked = false
            }
        }

        @HandleEvent
        private fun onWorldChange() {
            sentSinceWorldChange = false
        }

        @HandleEvent(priority = HandleEvent.LOW)
        private fun onRepoReload(event: RepositoryReloadEvent) {
            extraPatterns = patternGroup.getUnusedPatterns()
        }

        private fun filterTabList(tabList: List<Component>): List<Component> {
            var playerListFound = false
            var infoFound = false

            val headers = generateSequence(0) { it + 20 }.take(4).map { it to tabList.getOrNull(it) }

            val removeIndexes = mutableListOf<Int>()

            headers.forEach { (index, header) ->
                if (PLAYER_LIST.pattern.matches(header)) {
                    if (playerListFound) removeIndexes.add(index - removeIndexes.size)
                    else playerListFound = true
                }

                if (INFO.pattern.matches(header)) {
                    if (infoFound) removeIndexes.add(index - removeIndexes.size)
                    else infoFound = true
                }
            }

            return tabList.transformIf({ size > 81 }, { dropLast(size - 80) }).editCopy {
                removeIndexes.forEach {
                    removeAt(it)
                }
            }
        }

        fun reSendEvents() = entries.forEach {
            if (it.isActive) {
                it.postNewEvent(it.lines)
            } else {
                it.postClearEvent()
            }
        }

        /**
         * Makes the widget post a [WidgetUpdateEvent] on the next tab list update even if its lines are unchanged.
         */
        fun forceUpdateWidget(widget: TabWidget) {
            if (widget.isActive) {
                widget.forceNextUpdate = true
            }
        }
    }

    // <editor-fold defaultstate="collapsed" desc="Generated by @VirtualEnum. Do not edit, run the generateVirtualEnums Gradle task.">
    sealed class Type : VirtualEnumEntry<TabWidget>() {
        companion object : VirtualEnumCompanion<TabWidget, Type>()
    }
    data object PlayerList : Type()
    data object Info : Type()
    data object Area : Type()
    data object Server : Type()
    data object Gems : Type()
    data object FairySouls : Type()
    data object Profile : Type()
    data object SbLevel : Type()
    data object Bank : Type()
    data object Interest : Type()
    data object Soulflow : Type()
    data object Pet : Type()
    data object PetTraining : Type()
    data object PetSitter : Type()
    data object FireSale : Type()
    data object Election : Type()
    data object Event : Type()
    data object Skills : Type()
    data object Stats : Type()
    data object Guests : Type()
    data object Coop : Type()
    data object Island : Type()
    data object Minion : Type()
    data object JerryIslandClosing : Type()
    data object NorthStars : Type()
    data object Collection : Type()
    data object JacobContest : Type()
    data object Slayer : Type()
    data object DailyQuests : Type()
    data object ActiveEffects : Type()
    data object Bestiary : Type()
    data object Essence : Type()
    data object Forge : Type()
    data object Timers : Type()
    data object DungeonStats : Type()
    data object Party : Type()
    data object Trapper : Type()
    data object Commissions : Type()
    data object Powder : Type()
    data object Crystal : Type()
    data object UnclaimedChests : Type()
    data object Rain : Type()
    data object Broodmother : Type()
    data object EyesPlaced : Type()
    data object Protector : Type()
    data object Dragon : Type()
    data object Volcano : Type()
    data object Reputation : Type()
    data object FactionQuests : Type()
    data object TrophyFish : Type()
    data object RiftInfo : Type()
    data object RiftShen : Type()
    data object RiftBarry : Type()
    data object Composter : Type()
    data object GardenLevel : Type()
    data object Copper : Type()
    data object Sowdust : Type()
    data object Pests : Type()
    data object PestTraps : Type()
    data object FullTraps : Type()
    data object NoBait : Type()
    data object Visitors : Type()
    data object CropMilestone : Type()
    data object PrivateIslandCrystals : Type()
    data object OldPetSitter : Type()
    data object DungeonHubProgress : Type()
    data object DungeonPuzzle : Type()
    data object DungeonParty : Type()
    data object DungeonPlayerStats : Type()
    data object DungeonSkillsAndStats : Type()
    data object DungeonAccountInfoLine : Type()
    data object DungeonStatsLine : Type()
    data object FrozenCorpses : Type()
    data object Scrap : Type()
    data object EventTrackers : Type()
    data object AgathaContest : Type()
    data object MiriaContest : Type()
    data object MoongladeBeacon : Type()
    data object Salts : Type()
    data object ForestWhispers : Type()
    data object ShardTraps : Type()
    data object StarbornTemple : Type()
    data object Pity : Type()
    data object PickaxeCooldown : Type()
    // </editor-fold>
}
