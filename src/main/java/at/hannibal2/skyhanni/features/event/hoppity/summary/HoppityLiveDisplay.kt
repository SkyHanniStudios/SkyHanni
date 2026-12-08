package at.hannibal2.skyhanni.features.event.hoppity.summary

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.event.hoppity.summary.HoppityEventSummaryConfig.HoppityStat
import at.hannibal2.skyhanni.config.features.event.hoppity.summary.HoppityLiveDisplayConfig
import at.hannibal2.skyhanni.config.features.event.hoppity.summary.HoppityLiveDisplayConfig.HoppityDateTimeFormat.RELATIVE
import at.hannibal2.skyhanni.config.features.event.hoppity.summary.HoppityLiveDisplayConfig.HoppityLiveDisplayInventoryType
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage.HoppityEventStats
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.minecraft.KeyPressEvent
import at.hannibal2.skyhanni.features.event.hoppity.HoppityApi
import at.hannibal2.skyhanni.features.event.hoppity.HoppityApi.getEventEndMark
import at.hannibal2.skyhanni.features.event.hoppity.HoppityApi.getEventStartMark
import at.hannibal2.skyhanni.features.event.hoppity.HoppityApi.getHoppityEventNumber
import at.hannibal2.skyhanni.features.event.hoppity.HoppityEggLocator
import at.hannibal2.skyhanni.features.event.hoppity.HoppityEggType
import at.hannibal2.skyhanni.features.event.hoppity.HoppityRabbitTheFishChecker.mealEggInventoryPattern
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.StatString
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.buildEmptyFallback
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.dropConsecutiveEmpties
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.getMealEggCounts
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.getSpawnedEggCountsWithInfPossible
import at.hannibal2.skyhanni.features.event.hoppity.summary.HoppityEventSummary.getYearStats
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFShopPrice.menuNamePattern
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils.afterChange
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.getCountdownFormat
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.InventoryGuiScaleCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addCenteredString
import at.hannibal2.skyhanni.utils.renderables.container.ContainerRenderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

private typealias DTType = HoppityLiveDisplayConfig.HoppityDateTimeDisplayType

@SkyHanniModule
object HoppityLiveDisplay {

    /**
     * REGEX-TEST: Hoppity's Collection
     * REGEX-TEST: (1/2) Hoppity's Collection
     * REGEX-TEST: Chocolate Factory Milestones
     * REGEX-TEST: Chocolate Shop Milestones
     */
    private val miscCfInventoryPatterns by CFApi.patternGroup.pattern(
        "cf.inventory",
        "(?:\\(\\d*\\/\\d*\\) )?Hoppity's Collection|Chocolate (?:Factory|Shop) Milestones|Rabbit Hitman",
    )

    private val eventConfig get() = SkyHanniMod.feature.event.hoppityEggs
    private val config get() = eventConfig.eventSummary.liveDisplay
    private val storage get() = ProfileStorageData.profileSpecific
    private val currentSbYear get() = SkyBlockTime.now().year

    private data class RenderableOverrideOperation(
        val statStrings: List<StatString>,
        val baseRenderable: Renderable,
        val stats: HoppityEventStats,
        val year: Int,
    )

    private val renderableOverridesOperationList by lazy {
        buildMap<HoppityStat, (RenderableOverrideOperation) -> Renderable> {
            put(HoppityStat.MEAL_EGGS_FOUND) { (_, baseRenderable, stats, year) ->
                val hoverTips = stats.buildMealEggHover(year).map { CFApi.partyModeReplace(it) }
                if (!config.mealEggHover || hoverTips.isEmpty()) baseRenderable
                else Renderable.hoverTips(baseRenderable, hoverTips)
            }
        }
    }

    private var lastKnownStatHash = 0
    private var lastKnownInInvState = false
    private var currentTimerActive = false
    private var displayCardRenderables: List<Renderable> = emptyList()
    private var lastToggleMark: SimpleTimeMark = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onInventoryClose() = reCheckInventoryState()

    @HandleEvent
    private fun onInventoryFullyOpened() = reCheckInventoryState()

    private fun reCheckInventoryState() {
        if (isInInventory() != lastKnownInInvState) {
            lastKnownInInvState = !lastKnownInInvState
            lastKnownStatHash = 0
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onSecondPassed() {
        reCheckInventoryState()
        if (!currentTimerActive) return
        lastKnownStatHash = 0
    }

    @HandleEvent
    fun onConfigLoad() {
        eventConfig.eventSummary.statDisplayList.afterChange {
            lastKnownStatHash = 0
        }
        CFApi.config.partyMode.afterChange {
            lastKnownStatHash = 0
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onKeyPress(event: KeyPressEvent) {
        reCheckInventoryState()
        if (!config.enabled) return
        if (config.toggleKeybind == InputConstants.UNKNOWN || event.key != config.toggleKeybind) return
        // Only toggle from inventory if the user is in the Chocolate Factory
        if (MinecraftCompat.screen != null && !CFApi.inChocolateFactory) return
        if (lastToggleMark.passedSince() < 250.milliseconds) return
        val storage = storage ?: return
        storage.hoppityStatLiveDisplayToggledOff = !storage.hoppityStatLiveDisplayToggledOff
        lastToggleMark = SimpleTimeMark.now()
    }

    private var inventoryOpen = false

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderTop() {
        if (!liveDisplayEnabled()) return

        val stats = getYearStats(HoppityEventSummary.statYear) ?: return
        // Calculate a 'hash' of the stats to determine if they have changed
        val statsHash = stats.hashCode()
        val invCurrentlyOpen = InventoryUtils.inAnyInventory()
        if (inventoryOpen != invCurrentlyOpen) {
            inventoryOpen = invCurrentlyOpen
            lastKnownStatHash = 0
        }
        if (statsHash != lastKnownStatHash) {
            lastKnownStatHash = statsHash
            displayCardRenderables = buildDisplayRenderables(stats, HoppityEventSummary.statYear)
        }

        if (invCurrentlyOpen) {
            InventoryGuiScaleCompat.withOriginalHudScale {
                renderDisplay()
            }
        } else {
            renderDisplay()
        }
    }

    private fun renderDisplay() {
        eventConfig.eventSummary.liveDisplayPosition.renderRenderables(
            displayCardRenderables,
            posLabel = "Hoppity's Hunt Stats",
        )
    }

    private fun liveDisplayEnabled(): Boolean {
        val isToggledOff = storage?.hoppityStatLiveDisplayToggledOff ?: true
        val isEnabled = config.enabled
        val isIslandEnabled = !config.onlyHoppityIslands || HoppityApi.onHoppityIsland()
        val isEventEnabled = !config.onlyDuringEvent || HoppityApi.isHoppityEvent()
        val isEggLocatorEnabled = !config.mustHoldEggLocator || InventoryUtils.itemInHandId == HoppityEggLocator.locatorItem
        val isInventoryEnabled = config.specificInventories.isEmpty() || inMatchingInventory()

        return !isToggledOff &&
            isEnabled &&
            isIslandEnabled &&
            isEventEnabled &&
            isEggLocatorEnabled &&
            isInventoryEnabled
    }

    private fun inMatchingInventory(): Boolean {
        val setting = config.specificInventories
        val currentScreen = MinecraftCompat.screen
            ?: return HoppityLiveDisplayInventoryType.NO_INVENTORY in setting

        // Get the inventory name and check if it matches any of the specific inventories
        val inventoryName = InventoryUtils.openInventoryName()

        val inChocolateFactory = CFApi.inChocolateFactory ||
            menuNamePattern.matches(inventoryName) ||
            miscCfInventoryPatterns.matches(inventoryName)

        return when {
            currentScreen is InventoryScreen -> HoppityLiveDisplayInventoryType.OWN_INVENTORY
            inChocolateFactory -> HoppityLiveDisplayInventoryType.CHOCOLATE_FACTORY
            inventoryName == "Hoppity" -> HoppityLiveDisplayInventoryType.HOPPITY
            mealEggInventoryPattern.matches(inventoryName) -> HoppityLiveDisplayInventoryType.MEAL_EGGS
            else -> return false
        } in setting
    }

    private fun isInInventory(): Boolean =
        MinecraftCompat.screen is InventoryScreen || MinecraftCompat.screen is ContainerScreen

    private fun HoppityEventStats.buildMealEggHover(statYear: Int): List<String> = buildList {
        val spawnedEggs: Map<HoppityEggType, Int> = getSpawnedEggCountsWithInfPossible(statYear).takeIfNotEmpty() ?: return@buildList
        val totalSpawnedEggs = spawnedEggs.values.sum()

        val totalMealsFound = getMealEggCounts().sumAllValues().toInt()
        val (totalPercentFormat, totalColor) = getFoundPercentFormat(totalMealsFound, totalSpawnedEggs)
        val totalColorFormat = totalColor.getChatColor()
        val totalCountFormat = "$totalColorFormat$totalMealsFound§7/§a$totalSpawnedEggs"
        val totalFinalPercentFormat = "§8(§7$totalPercentFormat§8)"
        add("§7Total: $totalCountFormat $totalFinalPercentFormat")
        add("§8${"▬".repeat(16)}")

        spawnedEggs.filter { it.value > 0 }.forEach { (type, spawnCount) ->
            val amountCollected = mealsFound[type] ?: 0
            val (percentFormat, color) = getFoundPercentFormat(amountCollected, spawnCount)
            val colorFormat = color.getChatColor()
            val countFormat = "$colorFormat$amountCollected§7/§a$spawnCount"
            val finalPercentFormat = "§8(§7$percentFormat§8)"
            add("${type.coloredName}§7: $countFormat $finalPercentFormat")
        }
    }

    private fun getFoundPercentFormat(
        amountFound: Int,
        amountTotal: Int,
    ): Pair<String, LorenzColor> {
        if (amountTotal == 0) return "0%" to LorenzColor.RED

        val rawPercent = amountFound.toDouble() * 100.0 / amountTotal
        val percentText = CFApi.partyModeReplace("${rawPercent.roundToInt()}%")

        val percentageColor = when {
            rawPercent > 90 -> LorenzColor.GREEN
            rawPercent > 50 -> LorenzColor.YELLOW
            else -> LorenzColor.RED
        }
        return percentText to percentageColor
    }

    private fun buildTitle(statYear: Int) = Renderable.vertical(horizontalAlign = RenderUtils.HorizontalAlignment.LEFT) {
        addString(
            CFApi.partyModeReplace(
                when (statYear) {
                    Int.MAX_VALUE -> "§dHoppity's Hunt All-Time Stats"
                    else -> "§dHoppity's Hunt #${getHoppityEventNumber(statYear)} Stats"
                },
            ),
            horizontalAlign = RenderUtils.HorizontalAlignment.LEFT,
        )
        if (statYear == Int.MAX_VALUE) {
            val numberEvents = storage?.hoppityEventStats?.keys?.count { it <= currentSbYear } ?: 0
            addCenteredString(
                CFApi.partyModeReplace("§7Compiled from §f$numberEvents §7events"),
            )
            return@vertical
        }

        val eventEnd = getEventEndMark(statYear)
        val isHoppity = HoppityApi.isHoppityEvent()

        val isCurrentEvent = isHoppity && HoppityEventSummary.statYear == currentSbYear
        val isPastEvent = HoppityEventSummary.statYear < currentSbYear || (HoppityEventSummary.statYear == currentSbYear && !isHoppity)

        val configMatches = when {
            isCurrentEvent -> config.dateTimeDisplay.contains(DTType.CURRENT)
            isPastEvent -> config.dateTimeDisplay.contains(DTType.PAST_EVENTS)
            else -> config.dateTimeDisplay.contains(DTType.NEXT_EVENT)
        }
        if (!configMatches) return@vertical

        val (timeMarkFormat, timeMarkAbs) = when {
            isCurrentEvent || isPastEvent -> eventEnd
            else -> getEventStartMark(HoppityEventSummary.statYear)
        }.formatForHoppity()

        val grammarFormat = when {
            isCurrentEvent -> if (timeMarkAbs) "Ends" else "Ends in"
            isPastEvent -> if (timeMarkAbs) "" else " ago"
            else -> if (timeMarkAbs) "Starts" else "Starts in"
        }

        val text = when {
            isCurrentEvent -> "§7$grammarFormat §b$timeMarkFormat"
            isPastEvent -> "§7Ended §b$timeMarkFormat$grammarFormat"
            else -> "§7$grammarFormat §b$timeMarkFormat"
        }

        val eventStart = eventEnd - 31.hours
        add(
            Renderable.hoverTips(
                CFApi.partyModeReplace(text),
                tips = listOf(
                    "§7From: §b${eventStart.format()}",
                    "§7Until: §b${eventEnd.format()}",
                ),
            ),
        )
    }

    private fun SimpleTimeMark.format(): String {
        val date = toLocalDate()
        val now = LocalDateTime.now()
        val pattern = if (date.year != now.year) {
            "yyyy MMM d h:mm a"
        } else {
            "MMM d h:mm a"
        }
        return formattedDate(pattern)
    }

    private fun SimpleTimeMark.formatForHoppity(): Pair<String, Boolean> =
        if (SkyHanniMod.feature.event.hoppityEggs.eventSummary.liveDisplay.dateTimeFormat == RELATIVE)
            Pair(passedSince().absoluteValue.format(maxUnits = 2), false)
        else {
            val countDownFormat = toLocalDateTime().getCountdownFormat()
            Pair(formattedDate(countDownFormat), true)
        }

    private fun buildYearSwitcherRenderables(currentStatYear: Int): List<Renderable>? {
        val storage = storage ?: return null
        val statsStorage = storage.hoppityEventStats

        val isNextEventEnabled = config.dateTimeDisplay.contains(DTType.NEXT_EVENT)
        val isAllTimeEnabled = config.showAllTime

        val isAllTime = currentStatYear == Int.MAX_VALUE
        val nextYear = currentSbYear + 1
        val isAlreadyNextEvent = currentStatYear == nextYear
        val predecessorYear = statsStorage.keys.filter {
            it < currentStatYear && (it != nextYear || isNextEventEnabled)
        }.maxOrNull()
        val successorYear =
            if (isAllTime) null
            else statsStorage.keys.filter { it in (currentStatYear + 1)..<nextYear }.minOrNull()

        val predecessorButton = predecessorYear?.let {
            buildStatYearSwitcher(
                "Hunt #${getHoppityEventNumber(it)}".toLeftButtonString(),
                it,
            )
        }

        val successorButton = successorYear?.let {
            buildStatYearSwitcher(
                "Hunt #${getHoppityEventNumber(it)}".toRightButtonString(),
                it,
            )
        }

        val nextEventButton = buildStatYearSwitcher(
            "Next Hunt".toRightButtonString(),
            nextYear,
        ).takeIf { isNextEventEnabled && !isAlreadyNextEvent && !isAllTime }

        val allTimeButton = buildStatYearSwitcher(
            "All-Time".toRightButtonString(),
            Int.MAX_VALUE,
        ).takeIf { isAllTimeEnabled && !isAllTime }

        val rightButton = successorButton
            ?: nextEventButton
            ?: allTimeButton

        return listOfNotNull(
            predecessorButton,
            rightButton,
        )
    }

    private fun buildDisplayRenderables(stats: HoppityEventStats?, statYear: Int): List<Renderable> = buildList {
        if (stats == null) return@buildList
        currentTimerActive = true

        add(buildTitle(statYear))
        tryAddYearSwitchers(statYear)
        add(stats.getRenderableContainer(statYear))
    }

    private fun HoppityEventStats.getRenderableContainer(
        statYear: Int,
    ): Renderable = Renderable.vertical(
        HoppityEventSummary.getMappedStatStrings(this, statYear)
            .dropConsecutiveEmpties()
            .mapToRenderables(this, statYear)
            .let { renderableList ->
                val isCurrentEvent = HoppityApi.isHoppityEvent() && statYear == currentSbYear
                val isEmpty = renderableList.isEmpty() || renderableList.all { it.isEmpty() }

                if (isEmpty) buildEmptyFallback(isCurrentEvent).map {
                    Renderable.text(CFApi.partyModeReplace(it.string))
                } else renderableList
            },
    )

    private fun MappedStatStrings.mapToRenderables(
        stats: HoppityEventStats,
        statYear: Int,
    ): MutableList<Renderable> = map { (stat, statStrings) ->
        val baseRenderable = Renderable.vertical(
            statStrings.map { Renderable.text(CFApi.partyModeReplace(it.string)) },
        )
        renderableOverridesOperationList[stat]?.invoke(
            RenderableOverrideOperation(
                statStrings = statStrings,
                baseRenderable = baseRenderable,
                stats = stats,
                year = statYear,
            ),
        ) ?: baseRenderable
    }.toMutableList()

    private fun Renderable.isEmpty(): Boolean = this is StringRenderable && text.trim().isEmpty() ||
        this is ContainerRenderable && renderables.all { it.isEmpty() }

    private fun MutableList<Renderable>.tryAddYearSwitchers(statYear: Int) {
        if (!isInInventory()) return
        val renderable = buildYearSwitcherRenderables(statYear) ?: return
        val container = Renderable.horizontal(
            renderable,
            spacing = 5,
            horizontalAlign = RenderUtils.HorizontalAlignment.LEFT,
        )
        add(container)
    }

    private fun buildStatYearSwitcher(text: String, year: Int) =
        Renderable.optionalLink(text, onLeftClick = { HoppityEventSummary.statYear = year })

    private fun String.toLeftButtonString() = CFApi.partyModeReplace("§d[ §r§f§l<- §r§7$this §r§d]")
    private fun String.toRightButtonString() = CFApi.partyModeReplace("§d[ §7$this §r§f§l-> §r§d]")
}
