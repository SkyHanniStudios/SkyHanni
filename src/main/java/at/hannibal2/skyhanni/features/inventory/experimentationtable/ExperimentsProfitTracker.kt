package at.hannibal2.skyhanni.features.inventory.experimentationtable

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ExperimentationTableApi
import at.hannibal2.skyhanni.api.ExperimentationTableApi.experienceBottlePattern
import at.hannibal2.skyhanni.api.ExperimentationTableApi.experimentRenewPattern
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ItemAddManager
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.ItemAddEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.experiments.TableTaskCompletedEvent
import at.hannibal2.skyhanni.events.experiments.TableXPBottleUsedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceSource
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getNpcPrice
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStackOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.StringUtils.pluralize
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSearchString
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import at.hannibal2.skyhanni.utils.tracker.ItemTrackerData
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyHanniItemTracker
import com.google.gson.annotations.Expose
import kotlin.math.absoluteValue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object ExperimentsProfitTracker {
    private val config get() = SkyHanniMod.feature.inventory.experimentationTable.experimentsProfitTracker
    private val tracker = SkyHanniItemTracker(
        "Experiments Profit Tracker",
        ::Data,
        { it.experimentation.experimentsProfitTracker },
        trackerConfig = { config.perTrackerConfig }
    ) { drawDisplay(it) }

    // Warn once per session about tracking XP bottle usage
    private var warnedAboutTracking = false

    data class Data(
        @Expose var experimentsDone: Long = 0L,
        @Expose var xpGained: Long = 0L,
        @Expose var bitCost: Long = 0L,
        @Expose var startCost: Long = 0L,
        @Expose var timeWasted: MutableMap<ExperimentationTableApi.ExperimentationTaskType, Duration> = enumMapOf(),
    ) : ItemTrackerData<SessionUptime.Normal>(SessionUptime.Normal::class) {
        override fun getDescription(timesGained: Long): List<String> {
            val percentage = timesGained.toDouble() / experimentsDone
            val dropRate = percentage.coerceAtMost(1.0).formatPercentage()
            return listOf(
                "§7Dropped §e${timesGained.addSeparators()} §7times.",
                "§7Your drop rate: §c$dropRate.",
            )
        }

        override fun getCoinName(item: TrackedItem) = ""
        override fun getCoinDescription(item: TrackedItem) = emptyList<String>()
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onItemAdd(event: ItemAddEvent) {
        if (!isEnabled() || !config.enabled || event.source != ItemAddManager.Source.COMMAND) return
        tracker.addItem(event.internalName, event.amount, command = true)
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        experimentRenewPattern.matchMatcher(event.cleanMessage) {
            val increments = mapOf(1 to 150, 2 to 300, 3 to 500)
            tracker.modify {
                it.bitCost += increments.getValue(group("current").toInt())
            }
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onTableTaskCompleted(event: TableTaskCompletedEvent) {
        tracker.modify {
            if (event.type == ExperimentationTableApi.ExperimentationTaskType.SUPERPAIRS) {
                it.experimentsDone++
            }
            it.xpGained += event.enchantingXpGained ?: 0L
        }
        event.loot.forEach { (item, count) ->
            tracker.addItem(item, count, command = false)
        }
    }

    private val allowedSlots = listOf(11, 12, 14, 15)
    private val bottlesInventory = InventoryDetector { ExperimentationTableApi.bottlesOfEnchantingInventoryPattern }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!isEnabled() || !bottlesInventory.isInside() || !allowedSlots.contains(event.slotId)) return
        val internalName = event.slot?.item?.getInternalNameOrNull()?.takeIf {
            experienceBottlePattern.matches(it.asString())
        } ?: return

        // If you click the button with a bottle of that type already in your inventory,
        // hypixel uses that one instead of buying one from the bazaar.
        val hasApplicableBottle = InventoryUtils.getItemsInOwnInventory().any {
            it.getInternalNameOrNull() == internalName
        }
        if (hasApplicableBottle) return

        tracker.modify {
            it.startCost -= calculateBottlePrice(internalName)
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onTableXpBottleUsed(event: TableXPBottleUsedEvent) {
        if (!isEnabled() || !config.trackUsedBottles) return
        val bottlePrice = calculateBottlePrice(event.internalName)
        tracker.modify {
            it.startCost -= (bottlePrice * event.amount)
        }
        if (warnedAboutTracking || !config.bottleWarnings) return
        warnedAboutTracking = true
        ChatUtils.clickToActionOrDisable(
            event.internalName.formatWarningString(event.amount),
            config::trackUsedBottles,
            actionName = "undo",
            action = {
                tracker.modify {
                    it.startCost += (bottlePrice * event.amount)
                    val bottleFormat = "bottle".pluralize(event.amount)
                    ChatUtils.chat("Un-did the tracking of ${event.amount} $bottleFormat!")
                }
            },
            oneTimeClick = true,
        )
    }

    private var lastAddedTimeWasted: SimpleTimeMark = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onSecondPassed() {
        if (ExperimentationTableApi.expOverInventoryPattern.matches(InventoryUtils.openInventoryName())) return
        if (!ExperimentationTableApi.inTable || !config.trackTimeSpent) {
            lastAddedTimeWasted = SimpleTimeMark.farPast()
            return
        }
        val currentType = ExperimentationTableApi.currentExperimentType ?: return
        lastAddedTimeWasted.takeIfInitialized()?.let { lastAdded ->
            tracker.modify {
                it.timeWasted.addOrPut(currentType, lastAdded.passedSince())
            }
        }
        lastAddedTimeWasted = SimpleTimeMark.now()
    }

    private fun NeuInternalName.formatWarningString(amount: Int) = buildString {
        val displayName = getItemStackOrNull()?.hoverName?.formattedTextCompatLeadingWhiteLessResets() ?: "XP Bottle"
        val amountFormat = "§8${amount}x ".takeIf { amount > 1 }.orEmpty()
        appendLine("§aExperiments Tracker§7:")
        appendLine("§eAutomatically tracked usage of $amountFormat$displayName §ewhile near the Experimentation Table§7.")
        appendLine("§7This warning can also be disabled in the config.")
    }

    private fun calculateBottlePrice(internalName: NeuInternalName): Int {
        val price = tracker.getPricePer(internalName)
        val npcPrice = internalName.getNpcPrice()
        return npcPrice.coerceAtLeast(price).toInt()
    }

    @HandleEvent
    fun onConfigLoad(event: ConfigLoadEvent) {
        config.profileProfitSetting.onToggle(tracker::update)
    }

    private fun drawDisplay(data: Data): List<Searchable> = buildList {
        addSearchString("§e§lExperiments Profit Tracker")

        val profitType = config.profileProfitSetting.get()

        val startCost = when {
            profitType.ignoreMaterialCost() || SkyHanniMod.feature.misc.tracker.priceSource == ItemPriceSource.NPC_SELL -> 0
            else -> data.startCost
        }

        val profit = tracker.drawItems(data, { true }, this) + startCost
        addSearchString("§eExperiments Done: §a${data.experimentsDone.addSeparators()}")

        if (config.trackTimeSpent) {
            val timeFormat = data.timeWasted.values.sumOf { it.inWholeSeconds }.seconds.format()
            addSearchString("§eTime Spent: §b$timeFormat")
        }

        val startCostFormat = startCost.absoluteValue
        val bitCostFormat = data.bitCost

        if (profitType.ignoreMaterialCost()) {
            add(
                Renderable.hoverTips(
                    "§eTotal Cost: §b${bitCostFormat.shortFormat()} bits",
                    listOf(
                        "§7You paid §b${bitCostFormat.addSeparators()} §7bits",
                        "§7for starting experiments.",
                    ),
                ).toSearchable(),
            )
        } else {
            add(
                Renderable.hoverTips(
                    "§eTotal Cost: §c-${startCostFormat.shortFormat()}§e/§b-${bitCostFormat.shortFormat()}",
                    listOf(
                        "§7You paid §c${startCostFormat.addSeparators()} §7coins and",
                        "§b${bitCostFormat.addSeparators()} §7bits for starting",
                        "§7experiments.",
                    ),
                ).toSearchable(),
            )
        }
        val duration = data.getTotalUptime()
        addAll(tracker.addTotalProfit(profit, data.experimentsDone, "experiment", duration, "Experiments"))

        val enchantingXpGained = data.xpGained
        add(
            Renderable.hoverTips(
                "§eTotal Enchanting Exp: §b${enchantingXpGained.shortFormat()}",
                listOf(
                    "§7You gained §b${enchantingXpGained.addSeparators()} §7Enchanting Exp",
                    "§7from experiments.",
                ),
            ).toSearchable(),
        )

        tracker.addPriceFromButton(this)
    }

    init {
        tracker.initRenderer(
            { config.position },
            inventory = ExperimentationTableApi.experimentationTableInventory,
            onlyOnIsland = IslandType.PRIVATE_ISLAND,
        ) { isEnabled() }
    }

    @HandleEvent(onlyOnIsland = IslandType.PRIVATE_ISLAND)
    private fun onIslandChange() {
        tracker.firstUpdate()
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetexperimentsprofittracker") {
            description = "Resets the Experiments Profit Tracker"
            category = CommandCategory.USERS_RESET
            simpleCallback { tracker.resetCommand() }
        }
    }

    private fun isEnabled() = config.enabled && ExperimentationTableApi.inDistanceToTable(5.0)
}
