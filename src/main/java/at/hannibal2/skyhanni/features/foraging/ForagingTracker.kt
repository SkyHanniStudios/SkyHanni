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
import at.hannibal2.skyhanni.utils.ItemNameResolver
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatDoubleOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSearchString
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import at.hannibal2.skyhanni.utils.tracker.BucketedItemTrackerData
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyHanniBucketedItemTracker
import com.google.gson.annotations.Expose
import net.minecraft.network.chat.Component
import java.util.regex.Matcher
import kotlin.time.Duration.Companion.seconds

private typealias DropCategory = ForagingTrackerConfig.TreeGiftBonusDropCategory

@SkyHanniModule
object ForagingTracker : SkyHanniBucketedItemTracker<ForagingTracker.TreeType, ForagingTracker.BucketData>(
    "Foraging Tracker",
    ::BucketData,
    { it.foraging.trackerData },
    { drawDisplay(it) },
    trackerConfig = { SkyHanniMod.feature.foraging.tracker.perTrackerConfig },
) {
    private val config get() = SkyHanniMod.feature.foraging.tracker

    enum class TreeType(private val displayName: String) {
        FIG("Fig"),
        MANGROVE("Mangrove"),
        HELIX("Helix"),
        ;

        val baseLog: NeuInternalName by lazy { "${name}_LOG".toInternalName() }
        val enchantedLog: NeuInternalName by lazy { "ENCHANTED_${name}_LOG".toInternalName() }

        override fun toString() = displayName

        companion object {
            fun byNameOrNull(name: String): TreeType? = TreeType.entries.find {
                it.name.equals(name, ignoreCase = true)
            }
        }
    }

    data class BucketData(
        @Expose var treesCut: MutableMap<TreeType, Long> = enumMapOf(),
        @Expose var wholeTreesCut: MutableMap<TreeType, Double> = enumMapOf(),
        @Expose var hotfExperience: MutableMap<TreeType, Long> = enumMapOf(),
        @Expose var foragingExperience: MutableMap<TreeType, Long> = enumMapOf(),
        @Expose var forestWhispers: MutableMap<TreeType, Long> = enumMapOf(),
    ) : BucketedItemTrackerData<TreeType, SessionUptime.Normal>(TreeType::class, SessionUptime.Normal::class) {
        override fun getDescription(bucket: TreeType?, timesGained: Long): List<String> {
            val divisor = getTreeCount().coerceAtLeast(1)
            val percentage = timesGained.toDouble() / divisor
            val dropRate = percentage.coerceAtMost(1.0).formatPercentage()
            return listOf(
                "§7Dropped §e${timesGained.addSeparators()} §7times.",
                "§7Your drop rate: §c$dropRate.",
            )
        }

        override fun getCoinName(bucket: TreeType?, item: TrackedItem) = "§6Coins"
        override fun getCoinDescription(bucket: TreeType?, item: TrackedItem): List<String> {
            val coinsFormat = item.totalAmount.shortFormat()
            return listOf(
                "§7Cutting trees gives you coins.",
                "§7You got §6$coinsFormat coins §7that way.",
            )
        }

        override fun TreeType.isBucketSelectable() = true
        override fun bucketName(): String = "tree"

        fun getTreeCount(): Long = selectedBucket?.let { treesCut[it] } ?: treesCut.values.sum()
        fun getWholeTreeCount(): Double = selectedBucket?.let { wholeTreesCut[it] } ?: wholeTreesCut.values.sum()
        fun getHotfExperience(): Long = selectedBucket?.let { hotfExperience[it] } ?: hotfExperience.values.sum()
        fun getForagingExperience(): Long = selectedBucket?.let { foragingExperience[it] } ?: foragingExperience.values.sum()
        fun getForestWhispers(): Long = selectedBucket?.let { forestWhispers[it] } ?: forestWhispers.values.sum()
    }

    private val patternGroup = RepoPattern.group("foraging.treegift")

    // <editor-fold desc="Patterns">
    /**
     * REGEX-TEST: §2§l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬
     */
    private val openCloseRewardPattern by patternGroup.pattern(
        "open-close-reward",
        "§2§l▬{64}",
    )

    /**
     * WRAPPED-REGEX-TEST: "                 §r§7You helped cut §r§a100% §r§7of the §r§aFig Tree§r§7."
     * WRAPPED-REGEX-TEST: "             §r§7You helped cut §r§a100% §r§7of the §r§aMangrove Tree§r§7."
     * WRAPPED-REGEX-TEST: "                 §r§7You helped cut §r§c15.2% §r§7of the §r§aFig Tree§r§7."
     */
    private val percentageContributedPattern by patternGroup.pattern(
        "contribution-percentage",
        " *(?:§.)+You helped cut (?<percentColor>§.)+(?<percentage>[\\d.]+)% (?:§.)+of the (?:§.)+(?<type>.*) Tree(?:§.)+\\.",
    )

    /**
     * REGEX-TEST: §f                       §e+5 rewards gained! §8(hover)
     * WRAPPED-REGEX-TEST: "                            §r§e+0 rewards gained!"
     */
    private val rewardsGainedPattern by patternGroup.pattern(
        "rewards-gained",
        "(?:§.)* *(?:§.)+\\+(?<count>[\\d,]+) rewards gained!(?: (?:§.)+\\(hover\\))?",
    )

    /**
     * REGEX-TEST: §2Forest Essence§r§8 x4
     * REGEX-TEST: §2Forest Essence§r§8 x12
     * REGEX-TEST: §2Forest Whispers §r§8x40
     * REGEX-TEST: §2Forest Whispers §r§8x100
     * REGEX-TEST: §3Foraging Experience §r§8x1,000
     * REGEX-TEST: §aHOTF Experience §8x10
     * REGEX-TEST: §aTender Wood §r§8x0-2
     * REGEX-TEST: §aVinesap §8x0-3
     * REGEX-TEST: §6Signal Enhancer §8(§a0.4%§8)
     */
    @Suppress("MaxLineLength")
    private val hoverRewardPattern by patternGroup.pattern(
        "hover-reward",
        "(?:§.)*(?<item>[^§\\s](?:[^§]*[^§\\s])?)(?:§.)*\\s*(?:§.)*§8\\s*x?(?:(?:0-)?(?<amount>[\\d,]+)|\\((?:§.)*(?<percentage>[\\d.]+)%(?:§.)*\\))",
    )

    /**
     * WRAPPED-REGEX-TEST: "                                §r§d§lBONUS GIFT"
     */
    private val bonusGiftSeparatorPattern by patternGroup.pattern(
        "bonus-gift.separator",
        " *(?:§.)+BONUS GIFT",
    )

    /**
     * WRAPPED-REGEX-TEST: "                          §r§7§r§aStretching Sticks §r§8(§r§a20%§r§8)"
     * WRAPPED-REGEX-TEST: "          §r§7§r§aEnchanted Book (§r§d§lFirst Impression I§r§a) §r§8(§r§a0.4%§r§8)"
     * WRAPPED-REGEX-TEST: "                           §r§7§r§fSweep Booster §r§8(§r§a1%§r§8)"
     * WRAPPED-REGEX-TEST: "                    §r§7§r§fForaging Wisdom Booster §r§8(§r§a0.5%§r§8)"
     * WRAPPED-REGEX-TEST: "                  §r§7§r§aEnchanted Book (§r§d§lMissile I§r§a) §r§8(§r§a0.2%§r§8)"
     * WRAPPED-REGEX-TEST: "                          §r§7§r§cTree the Fish §r§8(§r§a0.05%§r§8)"
     * WRAPPED-REGEX-TEST: "                            §r§6Chameleon §r§8(§r§a0.08%§r§8)"
     * WRAPPED-REGEX-TEST: "                    §r§7§r§fEnchanted Book (Karma I§r§f) §r§8(§r§a0.02%§r§8)"
     * WRAPPED-REGEX-FAIL: "                     §r§7A §r§dPhanflare §r§7fell from the Tree!"
     */
    private val bonusGiftRewardPattern by patternGroup.pattern(
        "bonus-gift.reward",
        " *(?:§.)*§r(?<item>.*) §r§8\\((?:§.)+(?<percentage>[\\d.]+)%(?:§.)+\\)",
    )

    /**
     * REGEX-TEST: §r§7A §r§dPhanpyre §r§7fell from the Tree!
     * REGEX-TEST: §r§7A §r§dPhanflare §r§7fell from the Tree!
     * REGEX-TEST: §r§7A §r§dDreadwing §r§7fell from the Tree!
     */
    private val phantomSpawnPattern by patternGroup.pattern(
        "bonus-gift.phantoms",
        " *(?:§.)+A (?:§.)+(?<phantom>.*) (?:§.)+fell from the Tree!",
    )

    /**
     * REGEX-TEST: ENCHANTED_FIG_LOG
     * REGEX-TEST: FIG_LOG
     * REGEX-TEST: ENCHANTED_MANGROVE_LOG
     * REGEX-TEST: MANGROVE_LOG
     */
    private val logInternalNamePattern by patternGroup.pattern(
        "log-internal-name",
        "(?<enchanted>ENCHANTED_)?(?<treeType>.*)_LOG",
    )
    // </editor-fold>

    init {
        initRenderer({ config.position }) { isInForagingArea() && heldItemEnabled() && config.enabled }
    }

    private fun heldItemEnabled() = !config.onlyHoldingAxe ||
        (isHoldingAxe() || lastAxeHeldTime.passedSince() < config.disappearingDelay.seconds)

    private fun isHoldingAxe() = InventoryUtils.getItemInHand()?.getItemCategoryOrNull() == ItemCategory.AXE || hasHeldAxe

    private var lastAxeHeldTime: SimpleTimeMark = SimpleTimeMark.farPast()
    private var hasHeldAxe: Boolean = false

    private fun drawDisplay(bucketData: BucketData): List<Searchable> = buildList {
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
        val baseLog = treeType.baseLog
        val enchantedLog = treeType.enchantedLog
        val baseLogsPerCraft = CompactorCraftApi.getUpgradeOrNull(baseLog)
            ?.takeIf { it.result == enchantedLog }
            ?.baseAmount
        val baseLogDelta = baseLogsPerCraft?.let { delta - deltaEnchanted * it } ?: delta
        if (baseLogDelta > 0) addItem(treeType, baseLog, baseLogDelta, command = false)
        if (deltaEnchanted > 0) addItem(treeType, enchantedLog, deltaEnchanted, command = false)
    }

    private fun SackChangeEvent.extractLogs(): List<LogSackChange> = sackChanges.asSequence()
        .filter { it.delta > 0 }.mapNotNull { change ->
            logInternalNamePattern.matchMatcher(change.internalName.asString()) {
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

        openCloseRewardPattern.matchMatcher(message) {
            onRewardSeparator()
        }
        if (!openLootLoop) return

        bonusGiftSeparatorPattern.matchMatcher(message) {
            openBonusGiftLoop = true
            return
        }

        percentageContributedPattern.matchMatcher(message) {
            readContribution()
        }

        rewardsGainedPattern.matchMatcher(message) {
            readRewardsGained(chatComponent)
        }

        phantomSpawnPattern.matchMatcher(message) {
            readPhantomSpawn(dropsJson)
        }

        if (openBonusGiftLoop) readBonusGiftReward()
    }

    private fun SkyHanniChatEvent.Allow.onRewardSeparator() {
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
            dataSibling.readHoverLoot()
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
        val item = bonusGiftRewardPattern.matchMatcher(message) { group("item") } ?: return
        val itemInternalName = resolveBonusGiftItemOrNull(item) ?: return

        if (isInForagingArea()) loot.addOrPut(itemInternalName, 1)

        val bonusDropTypeList = config.compactGiftBonusDropsList
        val inCategoryList = dropsJsonCategories.any {
            it.category in bonusDropTypeList && it.items.contains(itemInternalName)
        }
        if (inCategoryList) rareDrops.add(item)
    }

    private fun resolveBonusGiftItemOrNull(item: String): NeuInternalName? {
        val cleanItem = item.removeColor()
        if (ItemUtils.readBookType(cleanItem) == null) return NeuInternalName.fromItemNameOrNull(item)
        return ItemNameResolver.resolveEnchantedBook(cleanItem)
    }

    private fun SkyHanniChatEvent.Allow.tryBlock() {
        if (config.displayTreeGifts == FULL_GIFT || !openLootLoop) return
        blockedReason = "TREE_GIFT"
    }

    private fun Component.readHoverLoot() {
        val treeType = treeType ?: return
        lastHover = hover
        val lootLines = hover?.formattedTextCompat()?.split("\n")?.takeIfNotEmpty() ?: return
        ChatUtils.debug("found loot lines:\n${lootLines.joinToString("\n").replace("§", "&")}")
        lootLines.forEach { line ->
            val [item, amountString] = hoverRewardPattern.matchMatcher(line) {
                val amountString = if (groupOrNull("percentage") != null) "1" else group("amount")
                group("item") to amountString
            } ?: return@forEach
            ChatUtils.debug("found hover loot: $item x$amountString")
            val amount = amountString.formatIntOrNull() ?: return@forEach
            addHoverLoot(item, treeType, amount)
        }
    }

    private fun addHoverLoot(item: String, treeType: TreeType, amount: Int) {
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
                loot.addOrPut(it, amount)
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
