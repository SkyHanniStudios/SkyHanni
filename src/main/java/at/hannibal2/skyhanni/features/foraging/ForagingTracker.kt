package at.hannibal2.skyhanni.features.foraging

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.CompactorCraftApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.features.foraging.ForagingTrackerConfig
import at.hannibal2.skyhanni.config.features.foraging.ForagingTrackerConfig.TreeGiftDisplayMode
import at.hannibal2.skyhanni.data.IslandTypeTag
import at.hannibal2.skyhanni.data.jsonobjects.repo.TreeGiftBonusDropsJson
import at.hannibal2.skyhanni.events.ItemAddEvent
import at.hannibal2.skyhanni.events.ItemInHandChangeEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.foraging.ForagingTracker.drawDisplay
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemCategory
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatDoubleOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.romanToDecimal
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSearchString
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import at.hannibal2.skyhanni.utils.tracker.SkyHanniBucketedItemTracker
import net.minecraft.network.chat.Component
import java.util.regex.Matcher
import kotlin.time.Duration.Companion.seconds

private typealias DropCategory = ForagingTrackerConfig.TreeGiftBonusDropCategory
private typealias TreeType = ForagingTrackerLegacy.TreeType

@SkyHanniModule
object ForagingTracker : SkyHanniBucketedItemTracker<TreeType, ForagingTrackerLegacy.BucketData>(
    "Foraging Tracker",
    { ForagingTrackerLegacy.BucketData() },
    { it.foraging.trackerData },
    { drawDisplay(it) },
    trackerConfig = { SkyHanniMod.feature.foraging.tracker.perTrackerConfig },
) {
    private val config get() = SkyHanniMod.feature.foraging.tracker

    init {
        initRenderer({ config.position }) { isInForagingArea() && heldItemEnabled() && config.enabled }
    }

    private fun heldItemEnabled() = !config.onlyHoldingAxe ||
        (isHoldingAxe() || lastAxeHeldTime.passedSince() < config.disappearingDelay.seconds)

    private fun isHoldingAxe() = InventoryUtils.getItemInHand()?.getItemCategoryOrNull() == ItemCategory.AXE || hasHeldAxe

    private var lastAxeHeldTime: SimpleTimeMark = SimpleTimeMark.farPast()
    private var hasHeldAxe: Boolean = false

    private fun drawDisplay(bucketData: ForagingTrackerLegacy.BucketData): List<Searchable> = buildList {
        addSearchString("§a§lForaging Tracker")
        addBucketSelector(this, bucketData, "Tree Type")

        val treesContributedTo = bucketData.getTreeCount()
        if (treesContributedTo == 0L) return@buildList

        val profit = drawItems(bucketData, { true }, this)

        val foragingXp = bucketData.getForagingExperience()
        if (foragingXp > 0) addSearchString("§eForaging Experience: §3${foragingXp.addSeparators()}")

        val hotfXp = bucketData.getHotfExperience()
        if (hotfXp > 0) addSearchString("§eHOTF Experience: §a${hotfXp.addSeparators()}")

        val forestWhispers = bucketData.getForestWhispers()
        if (forestWhispers > 0) addSearchString("§eForest Whispers: §b${forestWhispers.addSeparators()}")

        val bucketFormat = bucketData.selectedBucket?.let { "$it " }.orEmpty()
        val baseFormat = "${bucketFormat}Trees Felled:"

        val wholeTreesFelled = bucketData.getWholeTreeCount()
        if (config.showWholeTrees && wholeTreesFelled > 0.0) {
            val preambleFormat = "Whole $baseFormat"
            val wholeRenderable = Renderable.hoverTips(
                Renderable.text("§e$preambleFormat ${wholeTreesFelled.addSeparators()}"),
                tips = bucketData.wholeTreesCut.mapNotNull { [treeType, count] ->
                    if (count <= 0.0) return@mapNotNull null
                    "§7Whole $treeType Trees cut: §a${count.addSeparators()}"
                },
            ).toSearchable("whole trees felled")
            add(wholeRenderable)
        }

        val totalRenderable = Renderable.hoverTips(
            Renderable.text("§e$baseFormat ${treesContributedTo.addSeparators()}"),
            tips = bucketData.treesCut.mapNotNull { [treeType, count] ->
                if (count <= 0) return@mapNotNull null
                "$treeType Tree contributions: §a${count.addSeparators()}"
            },
        ).toSearchable("trees felled")
        add(totalRenderable)

        val duration = bucketData.getTotalUptime()
        addAll(addTotalProfit(profit, treesContributedTo, "gift", duration, "Gifts"))
        addPriceFromButton(this)
    }

    @HandleEvent
    private fun onItemAdd(event: ItemAddEvent) {
        if (!isInForagingArea() || event.source != COMMAND) return
        event.addItemFromEvent()
    }

    @HandleEvent
    private fun onSackChange(event: SackChangeEvent) {
        if (!isInForagingArea()) return
        event.addLogs()
    }

    private data class LogSackChange(
        val treeType: TreeType,
        val delta: Int,
        val deltaEnchanted: Int,
    )

    private fun SackChangeEvent.addLogs() = extractLogs().groupBy { it.treeType }.mapValues { [_, changes] ->
        changes.fold(LogSackChange(changes.first().treeType, 0, 0)) { acc, change ->
            LogSackChange(
                change.treeType,
                acc.delta + change.delta,
                acc.deltaEnchanted + change.deltaEnchanted,
            )
        }
    }.values.forEach { (treeType, delta, deltaEnchanted) ->
        val baseLog = treeType.getBaseLog()
        val enchantedLog = treeType.getEnchantedLog()
        val baseLogsPerCraft = CompactorCraftApi.getUpgradeOrNull(baseLog)
            ?.takeIf { it.result == enchantedLog }
            ?.baseAmount
        val baseLogDelta = baseLogsPerCraft?.let { delta - deltaEnchanted * it } ?: delta
        if (baseLogDelta > 0) addItem(treeType, baseLog, baseLogDelta, command = false)
        if (deltaEnchanted > 0) addItem(treeType, enchantedLog, deltaEnchanted, command = false)
    }

    private fun SackChangeEvent.extractLogs(): List<LogSackChange> = sackChanges.asSequence()
        .filter { it.delta > 0 }.mapNotNull { change ->
            ForagingTrackerLegacy.logInternalNamePattern.matchMatcher(change.internalName.asString()) {
                val type = TreeType.byNameOrNull(group("treeType"))
                    ?: return@matchMatcher null
                val enchanted = groupOrNull("enchanted") != null
                LogSackChange(
                    type,
                    if (enchanted) 0 else change.delta,
                    if (enchanted) change.delta else 0,
                )
            }
        }.toList()

    // Chat FSM
    private var openLootLoop = false
    private var openBonusGiftLoop = false
    private var treeType: TreeType? = null
    private val loot = mutableMapOf<NeuInternalName, Int>()

    @HandleEvent
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isInIsland()) return
        event.tryReadLoot()
        event.tryBlock()
    }

    private val STRETCHING_STICKS = "STRETCHING_STICKS".toInternalName()
    private var currentStretchingSticks = 0

    @HandleEvent
    private fun onOwnInventoryItemUpdate() {
        if (!isInIsland()) return

        val stretchingSticksNow = InventoryUtils.getItemsInOwnInventory().filter {
            it.getInternalNameOrNull() == STRETCHING_STICKS
        }.sumOf { it.count }

        val change = stretchingSticksNow - currentStretchingSticks
        currentStretchingSticks = stretchingSticksNow
        if (change <= 0 || !isInForagingArea()) return
        val treeType = treeType ?: return
        addItem(treeType, STRETCHING_STICKS, change, command = false)
    }

    private data class DropCategoryData(
        val category: DropCategory,
        val items: List<NeuInternalName>,
    )

    private var dropsJson: TreeGiftBonusDropsJson? = null
    private var dropsJsonCategories: List<DropCategoryData> = emptyList()

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        dropsJson = event.getConstant<TreeGiftBonusDropsJson>("foraging/TreeGiftBonusDrops")
        val dropsJson = dropsJson ?: return
        dropsJsonCategories = buildList {
            add(DropCategoryData(DropCategory.UNCOMMON_DROPS, dropsJson.uncommonDrops))
            add(DropCategoryData(DropCategory.ENCHANTED_BOOKS, dropsJson.enchantedBooks))
            add(DropCategoryData(DropCategory.BOOSTERS, dropsJson.boosters))
            add(DropCategoryData(DropCategory.SHARDS, dropsJson.shards))
            add(DropCategoryData(DropCategory.RUNES, dropsJson.runes))
            add(DropCategoryData(DropCategory.MISC, dropsJson.miscDrops))
        }
    }

    private fun SkyHanniChatEvent.Allow.tryReadLoot() {
        val dropsJson = dropsJson ?: return

        ForagingTrackerLegacy.openCloseRewardPattern.matchMatcher(message) {
            toggleTreeGift()
        }
        if (!openLootLoop) return

        ForagingTrackerLegacy.bonusGiftSeparatorPattern.matchMatcher(message) {
            openBonusGiftLoop = true
            return
        }

        ForagingTrackerLegacy.percentageContributedPattern.matchMatcher(message) {
            readContribution()
        }

        ForagingTrackerLegacy.rewardsGainedPattern.matchMatcher(message) {
            readRewardsGained(chatComponent)
        }

        ForagingTrackerLegacy.phantomSpawnPattern.matchMatcher(message) {
            readPhantomSpawn(dropsJson)
        }

        if (openBonusGiftLoop) readBonusGiftReward()
    }

    private fun SkyHanniChatEvent.Allow.toggleTreeGift() {
        openLootLoop = !openLootLoop
        if (openLootLoop) {
            openBonusGiftLoop = false
        } else {
            sendTreeGiftStats()
            if (isInForagingArea()) {
                val treeType = treeType ?: TreeType.FIG
                loot.forEach { [item, count] ->
                    addItem(treeType, item, count, command = false)
                }
            }
            loot.clear()
        }
        if (config.displayTreeGifts != FULL_GIFT) blockedReason = "TREE_GIFT"
    }

    private fun Matcher.readContribution() {
        val percentage = group("percentage").formatDoubleOrNull() ?: return
        val percentColor = group("percentColor")
        lastPercentString = "$percentColor$percentage%"
        val type = group("type")
        treeType = TreeType.byNameOrNull(type)
        val treeType = treeType ?: return
        if (isInForagingArea()) {
            modify {
                it.treesCut.addOrPut(treeType, 1)
                it.wholeTreesCut.addOrPut(treeType, percentage / 100.0)
            }
        }
    }

    private fun Matcher.readRewardsGained(component: Component) {
        group("count").formatIntOrNull()?.let { lastRewardCount = it }
        val dataSibling = component.siblings.firstOrNull() ?: return
        if (isInForagingArea()) {
            dataSibling.getHoverLootPairs().forEach { [item, amount] ->
                loot.addOrPut(item, amount)
            }
        } else {
            lastHover = dataSibling.hover
        }
    }

    private fun Matcher.readPhantomSpawn(dropsJson: TreeGiftBonusDropsJson) {
        val mob = group("phantom")

        if (dropsJson.mobs.contains(mob) && config.compactGiftBonusDropsList.contains(MOBS)) {
            rareDrops.add("A wild §d$mob §fappeared!")
        }
    }

    private fun SkyHanniChatEvent.Allow.readBonusGiftReward() {
        val item = ForagingTrackerLegacy.bonusGiftRewardPattern.matchMatcher(message) { group("item") } ?: return
        val itemInternalName = resolveBonusGiftItemOrNull(item) ?: return

        if (isInForagingArea()) loot.addOrPut(itemInternalName, 1)

        val bonusDropTypeList = config.compactGiftBonusDropsList
        val inCategoryList = dropsJsonCategories.any {
            it.category in bonusDropTypeList && it.items.contains(itemInternalName)
        }
        if (inCategoryList) rareDrops.add(item)
    }

    private fun resolveBonusGiftItemOrNull(item: String): NeuInternalName? {
        val bookInternalName = ForagingTrackerLegacy.enchantedBookPattern.matchMatcher(item) {
            val book = group("book")
            val tier = group("tier").romanToDecimal()
            NeuInternalName.fromItemNameOrNull("$book $tier")
        }

        val rawInternalName = bookInternalName ?: NeuInternalName.fromItemNameOrNull(item)
        return rawInternalName?.fixRuneInternalName()
    }

    /**
     * Runes without NEU repo data resolve to their literal name with a ◆_ prefix.
     * Swaps it for AXE_, the prefix of their repo internal names.
     */
    private fun NeuInternalName.fixRuneInternalName(): NeuInternalName = if (startsWith("◆_")) replace("◆_", "AXE_") else this

    private fun SkyHanniChatEvent.Allow.tryBlock() {
        if (config.displayTreeGifts == FULL_GIFT || !openLootLoop) return
        blockedReason = "TREE_GIFT"
    }

    private fun Component.getHoverLootPairs(): Set<Pair<NeuInternalName, Int>> = buildSet {
        val treeType = treeType ?: return this
        lastHover = hover
        val lootLines = hover?.formattedTextCompat()?.split("\n")?.takeIfNotEmpty() ?: return this
        ChatUtils.debug("found loot lines:\n${lootLines.joinToString("\n").replace("§", "&")}")
        lootLines.forEach { line ->
            val [item, amountString] = ForagingTrackerLegacy.hoverRewardPattern.matchMatcher(line) {
                val amountString = if (groupOrNull("percentage") != null) "1" else group("amount")
                group("item") to amountString
            } ?: return@forEach
            ChatUtils.debug("found hover loot: $item x$amountString")
            val amount = amountString.formatIntOrNull() ?: return@forEach
            addHoverLoot(item, treeType, amount)
        }
    }

    private fun MutableSet<Pair<NeuInternalName, Int>>.addHoverLoot(item: String, treeType: TreeType, amount: Int) {
        when (item) {
            "HOTF Experience" -> modify {
                it.hotfExperience.addOrPut(treeType, amount.toLong())
            }

            "Foraging Experience" -> modify {
                it.foragingExperience.addOrPut(treeType, amount.toLong())
            }

            "Forest Whispers" -> modify {
                it.forestWhispers.addOrPut(treeType, amount.toLong())
            }

            else -> NeuInternalName.fromItemNameOrNull(item)?.let {
                ChatUtils.debug("Adding hover loot: $it x$amount")
                add(it to amount)
            }
        }
    }

    private var lastPercentString = ""
    private var lastRewardCount = 0
    private val rareDrops = mutableListOf<String>()
    private var lastHover: Component? = null

    private fun sendTreeGiftStats() {
        val lastTreeType = treeType ?: return
        if (config.displayTreeGifts == COMPACT_GIFT) {
            @Suppress("MaxLineLength")
            val message = "§9$lastTreeType Tree Gift. §7You helped cut $lastPercentString §7and gained §e$lastRewardCount rewards§a!"
            val component = message.asComponent()
            component.hover = lastHover
            ChatUtils.chat(component, prefix = false)
            rareDrops.forEach { drop ->
                ChatUtils.chat("§f - $drop", prefix = false)
            }
        }
        rareDrops.clear()
        lastHover = null
    }

    @HandleEvent
    private fun onIslandLeave() {
        if (!isInIsland()) return
        firstUpdate()
    }

    private fun isInIsland() = IslandTypeTag.FORAGING_CUSTOM_TREES.isInIsland()

    private fun isInRestlessCave() = SkyBlockUtils.graphArea == "Restless Cave"

    private fun isInForagingArea() = isInIsland() && !isInRestlessCave()

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetforagingtracker") {
            description = "Resets the Foraging Tracker."
            category = CommandCategory.USERS_RESET
            simpleCallback { resetCommand() }
        }
    }

    @HandleEvent
    private fun onItemInHandChange(event: ItemInHandChangeEvent) {
        if (!isInIsland()) return
        val isAxe = event.newItem.getItemStack().getItemCategoryOrNull() == ItemCategory.AXE
        if (isAxe != hasHeldAxe) {
            if (!isAxe) {
                lastAxeHeldTime = SimpleTimeMark.now()
            }
            hasHeldAxe = isAxe
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(since = 149, "foraging.tracker.compactGiftChats", "foraging.tracker.displayTreeGifts") { element ->
            ConfigUtils.migrateBooleanToEnum(element, TreeGiftDisplayMode.COMPACT_GIFT, TreeGiftDisplayMode.FULL_GIFT)
        }
    }
}
