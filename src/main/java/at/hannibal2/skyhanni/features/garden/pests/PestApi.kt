package at.hannibal2.skyhanni.features.garden.pests

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.arguments.EnumArgumentType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ScoreboardData
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.ItemInHandChangeEvent
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.ScoreboardUpdateEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.garden.pests.PestKillEvent
import at.hannibal2.skyhanni.events.garden.pests.PestSpawnEvent
import at.hannibal2.skyhanni.events.garden.pests.PestUpdateEvent
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.features.garden.plot.GardenPlot
import at.hannibal2.skyhanni.features.garden.plot.GardenPlotApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemCategory
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.LocationUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.LocationUtils.isInside
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object PestApi {

    val config get() = GardenApi.config.pests
    val storage get() = GardenApi.storage

    val lastPestKillTimes = TimeLimitedCache<PestType, SimpleTimeMark>(15.seconds)

    var scoreboardPests: Int
        get() = storage?.scoreboardPests ?: 0
        set(value) {
            storage?.scoreboardPests = value
        }

    private val gardenPestTypes = mutableMapOf<GardenPlot, List<PestType>>()
    private var lastCheckedPlot = 0

    private var lastPestKillTime = SimpleTimeMark.farPast()
    var lastPestSpawnTime = SimpleTimeMark.farPast()
    var lastTimeVacuumHeld = SimpleTimeMark.farPast()
    var lastTimeLassoHeld = SimpleTimeMark.farPast()

    fun hasVacuumInHand() = InventoryUtils.getItemInHand()?.getItemCategoryOrNull() == ItemCategory.VACUUM
    fun hasLassoInHand() = InventoryUtils.getItemInHand()?.getItemCategoryOrNull() == ItemCategory.LASSO
    fun hasVacuumOrLassoInHand() = hasVacuumInHand() || hasLassoInHand()

    fun hasSprayonatorInHand(): Boolean = SprayonatorType.getInHandOrNull() != null

    fun SprayType.getPests() = PestType.filterableEntries.filter { it.spray == this }

    val patternGroup = RepoPattern.group("garden.pests-api")

    /**
     * WRAPPED-REGEX-TEST: " §7 §aThe Garden §4§l§7 x1"
     * WRAPPED-REGEX-TEST: " §7 §cThe Garden §4§l§7 x8"
     */
    private val pestsInScoreboardPattern by patternGroup.pattern(
        "scoreboard.pests",
        " §7. §[ac]The Garden §4§l[\uE07F\uE018]§7 x(?<pests>.*)",
    )

    /**
     * WRAPPED-REGEX-TEST: " §7 §aPlot §7- §b22a"
     * WRAPPED-REGEX-TEST: " §7 §aThe Garden"
     */
    private val noPestsInScoreboardPattern by patternGroup.pattern(
        "scoreboard.no-pests",
        " §7. §a(?:The Garden|Plot §7- §b.+)$",
    )

    /**
     * WRAPPED-REGEX-TEST: "   §aPlot §7- §b4 §4§l§7 x1"
     */
    private val pestsInPlotScoreboardPattern by patternGroup.pattern(
        "scoreboard.plot.pests",
        "\\s*(?:§.)*Plot (?:§.)*- (?:§.)*(?<plot>.+) (?:§.)*[\uE07F\uE018](?:§.)* x(?<pests>\\d+)",
    )

    /**
     * WRAPPED-REGEX-TEST: " §aPlot §7- §b3"
     */
    private val noPestsInPlotScoreboardPattern by patternGroup.pattern(
        "scoreboard.plot.no-pests",
        "\\s*(?:§.)*Plot (?:§.)*- (?:§.)*(?<plot>.{1,3})$",
    )

    /**
     * REGEX-TEST: §4§l §cThis plot has §25 §2 Pests§c!
     */
    private val pestInventoryPattern by patternGroup.pattern(
        "inventory",
        "§4§l[\uE07F\uE018] §cThis plot has §.(?<amount>\\d+) §2[\uE07F\uE018] Pests?§c!",
    )

    /**
     * WRAPPED-REGEX-TEST: " Plots: 4, 12, 13, 18, 20"
     */
    private val infestedPlotsTabListPattern by patternGroup.pattern(
        "tablist.infected-plots-no-color",
        "\\sPlots: (?<plots>.*)",
    )

    /**
     * REGEX-TEST: §eYou received §a7x Enchanted Potato §efor killing a §2Locust§e!
     * REGEX-TEST: §eYou received §a6x Enchanted Cocoa Beans §efor killing a §2Moth§e!
     * REGEX-TEST: §eYou received §a64x Enchanted Sugar §efor killing a §2Mosquito§e!
     */
    val pestDeathChatPattern by patternGroup.pattern(
        "chat.pest-death",
        "§eYou received §a(?<amount>[0-9]*)x (?<item>.*) §efor killing an? §2(?<pest>.*)§e!",
    )
    val noPestsChatPattern by patternGroup.pattern(
        "chat.no-pests",
        "§cThere are not any Pests on your Garden right now! Keep farming!",
    )

    /**
     * REGEX-TEST: §9§lPEST TRAP #3§r
     * REGEX-TEST: §5§lMOUSE TRAP #2§r
     * REGEX-TEST: §6§lVERMIN TRAP #2
     */
    private val pestTrapPattern by patternGroup.pattern(
        "entity.pest-trap",
        "(?:§.)+§l(?<type>PEST|MOUSE|VERMIN) TRAP(?: #(?<number>\\d+))?(?:§.)*",
    )

    /**
     * REGEX-TEST: Stereo Harmony
     */
    private val stereoInventoryPattern by patternGroup.pattern(
        "stereo.inventory",
        "Stereo Harmony",
    )
    val stereoInventory = InventoryDetector { stereoInventoryPattern }

    /**
     * REGEX-TEST: §7Now Playing: §aWings of Harmony §8(Moth)
     * REGEX-TEST: §7Now Playing: §a§cNone
     */
    val stereoPlayingPattern by patternGroup.pattern(
        "stereo.playing",
        "§7Now Playing: (?:§.)*(?<vinyl>[^§]+).*",
    )

    /**
     * REGEX-TEST: PLAYING
     */
    val stereoPlayingItemPattern by patternGroup.pattern(
        "stereo.playing.item",
        "PLAYING",
    )

    private var firstScoreboardCheck = false

    private fun fixPests(loop: Int = 2) {
        DelayedRun.runDelayed(2.seconds) {
            val accurateAmount = getPlotsWithAccuratePests().sumOf { it.pests }
            val inaccurate = getPlotsWithInaccuratePests()
            val inaccurateAmount = inaccurate.size
            when {
                // if we can assume all inaccurate plots have 1 pest each
                scoreboardPests == accurateAmount + inaccurateAmount -> {
                    for (plot in inaccurate) {
                        plot.pests = 1
                        plot.isPestCountInaccurate = false
                    }
                }
                // if we can assume all the inaccurate pests are in the only inaccurate plot
                inaccurateAmount == 1 -> {
                    val plot = inaccurate.first()
                    plot.pests = scoreboardPests - accurateAmount
                    plot.isPestCountInaccurate = false
                }
                // when logic fails and we reach impossible pest counts
                accurateAmount + inaccurateAmount > scoreboardPests -> {
                    getInfestedPlots().forEach {
                        it.pests = 0
                        it.isPestCountInaccurate = true
                    }
                    if (loop > 0) fixPests(loop - 1)
                    else sendPestError()
                }
            }
        }
    }

    private fun updatePests() {
        if (!firstScoreboardCheck) return
        fixPests()
        PestUpdateEvent.post()
    }

    @HandleEvent(onlyOnIslandTypeTag = [HAS_OWN_PESTS])
    private fun onPlaySound(event: PlaySoundEvent) {
        if (config.muteVacuum && event.soundName == "entity.wither.shoot") {
            event.cancel()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onPestSpawn(event: PestSpawnEvent) {
        val plotNames = event.plotNames
        for (plotName in plotNames) {
            val plot = GardenPlotApi.getPlotByName(plotName)
            if (plot == null) {
                ChatUtils.userError("Open Plot Management Menu to load plot names and pest locations!")
                return
            }
            plot.isPestCountInaccurate = event.amountPests?.let {
                plot.pests += it
                false
            } ?: true
        }
        event.amountPests?.let { scoreboardPests += it }
        updatePests()
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (event.inventoryName != "Configure Plots") return

        for (plot in GardenPlotApi.plots) {
            if (plot.isBarn() || plot.locked || plot.uncleared) continue
            plot.pests = 0
            plot.isPestCountInaccurate = false
            val item = event.inventoryItems[plot.inventorySlot] ?: continue
            pestInventoryPattern.firstMatcher(item.getLore()) {
                plot.pests = group("amount").toInt()
            }
        }
        updatePests()
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (!event.isWidget(TabWidget.PESTS)) return

        infestedPlotsTabListPattern.firstMatcher(event.widget.lines.map { it.string }) {
            val tabListPlots = group("plots").removeColor().split(", ").map { it.toInt() }.toSet()
            val apiPlots = getInfestedPlots().map { it.id }.toSet()

            if (tabListPlots == apiPlots) return

            for (plot in GardenPlotApi.plots) {
                if (plot.id in tabListPlots) {
                    if (!plot.isPestCountInaccurate && plot.pests == 0) {
                        plot.isPestCountInaccurate = true
                    }
                } else {
                    plot.pests = 0
                    plot.isPestCountInaccurate = false
                }
            }
            updatePests()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onScoreboardChange(event: ScoreboardUpdateEvent) {
        if (!firstScoreboardCheck) return
        checkScoreboardLines(event.added)
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (noPestsChatPattern.matches(event.message)) {
            resetAllPests()
        }
    }

    @HandleEvent
    private fun onPestKill(event: PestKillEvent) {
        lastPestKillTime = SimpleTimeMark.now()
        removeNearestPest()
        GardenPlotApi.getCurrentPlot()?.let { gardenPestTypes.removeFromPlot(it, event.pestType) }
    }

    private val firstScoreboardTask = ScheduledTask("pest first scoreboard check") { checkFirstScoreboard() }

    private fun checkFirstScoreboard() {
        if (firstScoreboardCheck || !IslandType.GARDEN.isInIsland()) return
        checkScoreboardLines(ScoreboardData.sidebarLinesFormatted)
        firstScoreboardCheck = true
        updatePests()
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onIslandJoin() {
        if (!firstScoreboardTask.isPending) checkFirstScoreboard()
    }

    @HandleEvent
    private fun onWorldChange() {
        lastPestKillTime = SimpleTimeMark.farPast()
        lastTimeVacuumHeld = SimpleTimeMark.farPast()
        lastTimeLassoHeld = SimpleTimeMark.farPast()
        firstScoreboardCheck = false
        firstScoreboardTask.schedule(5.seconds.fromNow())
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onItemInHandChange(event: ItemInHandChangeEvent) {
        if (event.oldStack.getItemCategoryOrNull() == ItemCategory.VACUUM) {
            lastTimeVacuumHeld = SimpleTimeMark.now()
        }
        if (event.oldStack.getItemCategoryOrNull() == ItemCategory.LASSO) {
            lastTimeLassoHeld = SimpleTimeMark.now()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onMobFirstSeen(event: MobEvent.FirstSeen.SkyblockMob) {
        val type = PestType.getByNameOrNull(event.mob.name) ?: return
        val plot = GardenPlotApi.plots.find { it.box.isInside(event.mob.centerCords) } ?: return
        if (lastCheckedPlot != plot.id) gardenPestTypes[plot] = emptyList()
        if (plot.pests >= 1 && !plot.isPestCountInaccurate && (gardenPestTypes[plot]?.size ?: 0) == plot.pests) return

        gardenPestTypes.addToPlot(plot, type)
        lastCheckedPlot = plot.id
    }

    private fun MutableMap<GardenPlot, List<PestType>>.addToPlot(plot: GardenPlot, pestType: PestType) {
        this[plot] = this.getOrDefault(plot, emptyList()) + pestType
    }

    private fun MutableMap<GardenPlot, List<PestType>>.removeFromPlot(plot: GardenPlot, pestType: PestType) {
        val currentList = this[plot].orEmpty()
        val indexToRemove = currentList.indexOfFirst { it == pestType }
        if (indexToRemove != -1) {
            this[plot] = currentList.filterIndexed { index, _ -> index != indexToRemove }
        }
    }

    private fun getPlotsWithAccuratePests() = GardenPlotApi.plots.filter { it.pests > 0 && !it.isPestCountInaccurate }

    private fun getPlotsWithInaccuratePests() = GardenPlotApi.plots.filter { it.isPestCountInaccurate }

    fun getInfestedPlots() = GardenPlotApi.plots.filter { it.pests > 0 || it.isPestCountInaccurate }

    fun getPlotsWithoutPests() = GardenPlotApi.plots.filter { it.pests == 0 || !it.isPestCountInaccurate }

    fun getNearestInfestedPlot(ignoreSinglePestPlots: Boolean = false) = getInfestedPlots()
        .filterNot {
            ignoreSinglePestPlots && !it.isPestCountInaccurate && it.pests == 1
        }
        .minByOrNull { it.middle.distanceSqToPlayer() }

    fun isNearPestTrap() = EntityUtils.getEntitiesNearby<ArmorStand>(10.0).any {
        pestTrapPattern.matches(it.displayName.formattedTextCompat())
    }

    fun GardenPlot.getPestTypesInPlot() = gardenPestTypes.getOrDefault(this, emptyList())

    private fun removePests(removedPests: Int) {
        if (removedPests < 1) return
        repeat(removedPests) {
            removeNearestPest()
        }
    }

    private fun removeNearestPest() {
        val plot = getNearestInfestedPlot() ?: return updatePests()
        if (!plot.isPestCountInaccurate) plot.pests--
        scoreboardPests--
        updatePests()
    }

    private fun resetAllPests() {
        scoreboardPests = 0
        GardenPlotApi.plots.forEach {
            it.pests = 0
            it.isPestCountInaccurate = false
        }
        updatePests()
    }

    private fun sendPestError() {
        ErrorManager.logErrorStateWithData(
            "Error getting pest count",
            "Impossible pest count",
            "scoreboardPests" to scoreboardPests,
            "plots" to getInfestedPlots().map { "id: ${it.id} pests: ${it.pests} isInaccurate: ${it.isPestCountInaccurate}" },
            noStackTrace = true,
            betaOnly = true,
        )
    }

    private fun checkScoreboardLines(list: List<String>) {
        for (line in list) {
            // gets if there are no pests remaining in the garden
            noPestsInScoreboardPattern.matchMatcher(line) {
                if (scoreboardPests != 0 || getInfestedPlots().isNotEmpty()) {
                    resetAllPests()
                }
                return
            }

            // gets the total amount of pests in the garden
            pestsInScoreboardPattern.matchMatcher(line) {
                val newPests = group("pests").formatInt()
                if (newPests != scoreboardPests) {
                    scoreboardPests = newPests
                    updatePests()
                }
            }

            // gets the amount of pests in the current plot
            pestsInPlotScoreboardPattern.matchMatcher(line) {
                val plotName = group("plot")
                val pestsInPlot = group("pests").toInt()
                val plot = GardenPlotApi.getPlotByName(plotName) ?: return
                if (pestsInPlot != plot.pests || plot.isPestCountInaccurate) {
                    plot.pests = pestsInPlot
                    plot.isPestCountInaccurate = false
                    updatePests()
                }
            }

            // gets if there are no pests remaining in the current plot
            noPestsInPlotScoreboardPattern.matchMatcher(line) {
                val plotName = group("plot")
                val plot = GardenPlotApi.getPlotByName(plotName) ?: return
                if (plot.pests != 0 || plot.isPestCountInaccurate) {
                    plot.pests = 0
                    plot.isPestCountInaccurate = false
                    updatePests()
                }
            }
        }
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Garden Pests")

        if (!GardenApi.inGarden()) {
            event.addIrrelevant("not in garden")
            return
        }
        val disabled = with(config.pestFinder) {
            !showDisplay && !showPlotInWorld && teleportHotkey == InputConstants.UNKNOWN
        }
        if (disabled) {
            event.addIrrelevant("disabled in config")
            return
        }

        event.addIrrelevant {
            add("scoreboardPests is $scoreboardPests")
            add("")
            getInfestedPlots().forEach {
                add("id: ${it.id}")
                add(" name: ${it.name}")
                add(" isPestCountInaccurate: ${it.isPestCountInaccurate}")
                add(" pests: ${it.pests}")
                add(" ")
            }
        }
    }

    @HandleEvent
    private fun onCommand(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestpestkill") {
            description = "Simulates a pest kill"
            category = CommandCategory.DEVELOPER_TEST
            argCallback("pestType", EnumArgumentType.custom<PestType>({ it.name }, isGreedy = true)) { pestType ->
                PestKillEvent(pestType).post()
            }
            simpleCallback { PestKillEvent(PestType.UNKNOWN).post() }
        }
    }
}
