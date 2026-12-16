package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuSacksJson
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.NeuRepositoryReloadEvent
import at.hannibal2.skyhanni.events.SackChangeEvent
import at.hannibal2.skyhanni.events.SackDataUpdateEvent
import at.hannibal2.skyhanni.events.SackOpenEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFish
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.itemNameWithoutColor
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.NumberUtil.romanToDecimal
import at.hannibal2.skyhanni.utils.RegexUtils.findAll
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matchAll
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.StringUtils.removeNonAsciiNonColorCode
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.editCopy
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.google.gson.annotations.Expose

private typealias GemstoneQuality = SkyBlockItemModifierUtils.GemstoneQuality
private typealias GemstoneType = SkyBlockItemModifierUtils.GemstoneType

@SkyHanniModule
object SackApi {

    private val sackDisplayConfig get() = SkyHanniMod.feature.inventory.sackDisplay
    private val chatConfig get() = SkyHanniMod.feature.chat
    private val patternGroup = RepoPattern.group("data.sacks")
    private var lastOpenedInventory = ""

    val inventory = InventoryDetector { sackPattern }

    // <editor-fold desc="Patterns">
    /**
     * REGEX-TEST: Fishing Sack
     * REGEX-TEST: Enchanted Agronomy Sack
     */
    private val sackPattern by patternGroup.pattern(
        "sack",
        "^(?:.* Sack|Enchanted .* Sack)$",
    )

    /**
     * REGEX-TEST: §7Stored: §e28,183§7/60.5k
     * REGEX-TEST: §7Stored: §80§7/60.5k
     */
    @Suppress("MaxLineLength")
    private val numPattern by patternGroup.pattern(
        "number",
        "(?:(?:§[0-9a-f](?<level>I{1,3})§7:)?|(?:§7Stored:)?) (?<color>§[0-9a-f])(?<stored>[0-9.,kKmMbB]+)§7/(?<total>\\d+(?:[0-9.,]+)?[kKmMbB]?)",
    )

    /**
     * WRAPPED-REGEX-TEST: " Rough: 78,999 (78,999)"
     * WRAPPED-REGEX-TEST: " Rough: 78,999 (78,999)"
     * WRAPPED-REGEX-TEST: " Flawed: 604 (48,320)"
     * WRAPPED-REGEX-TEST: " Fine: 35 (224,000)"
     * WRAPPED-REGEX-TEST: " Amount: 5,968"
     */
    @Suppress("MaxLineLength")
    private val gemstoneCountPattern by patternGroup.pattern(
        "gemstone.count.colorless",
        " *(?<quality>[A-z]*): (?<stored>\\d+(?:\\.\\d+)?(?:(?:,\\d+)?)+[kKmM]?)(?: \\(\\d+(?:\\.\\d+)?(?:(?:,\\d+)?)+[kKmM]?\\))?",
    )

    /**
     * REGEX-TEST:  Rough Jade Gemstone
     * REGEX-TEST:  Rough Jade Gemstone
     * REGEX-TEST:  Rough Amber Gemstone
     * REGEX-TEST:  Rough Topaz Gemstone
     * REGEX-TEST:  Rough Sapphire Gemstone
     * REGEX-TEST:  Rough Amethyst Gemstone
     * REGEX-TEST:  Rough Jasper Gemstone
     * REGEX-TEST:  Rough Ruby Gemstone
     * REGEX-TEST:  Rough Opal Gemstone
     * REGEX-TEST:  Rough Onyx Gemstone
     * REGEX-TEST:  Rough Aquamarine Gemstone
     * REGEX-TEST:  Flawed Citrine Gemstone
     * REGEX-TEST:  Fine Peridot Gemstone
     * REGEX-TEST: Topaz Gemstones
     */
    private val gemstoneItemNamePattern by patternGroup.pattern(
        "gemstone.name.colorless",
        "(?:. )?(?:(?:Rough|Flawed|Fine) )?(?<gem>[^ ]+) Gemstones?",
    )

    /**
     * REGEX-TEST: ▶ No filter
     * REGEX-TEST: ▶ Rough
     * REGEX-TEST: ▶ Flawed
     * REGEX-TEST: ▶ Fine
     */
    private val gemstoneFilterPattern by patternGroup.pattern(
        "gemstone.filter.colorless",
        "▶ (?<quality>.*)",
    )

    /**
     * WRAPPED-REGEX-TEST: " -11 Fish Bait (Bait Sack)"
     */
    private val sackChangePattern by patternGroup.pattern(
        "change",
        """ *(?<delta>[+-][\d,]+) (?<item>.+) \((?<sacks>.+)\)""",
    )

    /**
     * REGEX-TEST: COMMON_HOOK
     */
    private val ignoreInternalNamePattern by patternGroup.pattern(
        "ignore.internal-name",
        "COMMON_HOOK",
    )
    // </editor-fold>

    var isTrophySack = false
    var gemstoneStackFilter: GemstoneQuality? = null
        private set
    private var isRuneSack = false
    private var isGemstoneSack = false
    private var sackRarity: TrophyRarity? = null

    /**
     * TODO merge all 3 lists into one:
     *
     * move item name (currently key) into AbstractSackItem
     * work with instance check
     * add custom function for render behaviour.
     * have only one render display function
     */
    //
    val sackItem = mutableMapOf<NeuInternalName, SackOtherItem>()
    val runeItem = mutableMapOf<String, SackRune>()
    val gemstoneItem = mutableMapOf<String, SackGemstone>()
    private val stackList = mutableMapOf<Int, SafeItemStack>()
    private const val GEMSTONE_FILTER_SLOT = 41

    // TODO replace string with internal name, but also test if this works for all items as expected!
    var sackListInternalNames = emptySet<String>()
        private set

    var sackListNames = emptySet<String>()
        private set

    private var uniqueSackItems: Set<NeuInternalName> = emptySet()

    var sacks = emptyMap<String, List<NeuInternalName>>()
        private set

    @HandleEvent
    private fun onInventoryClose() {
        isRuneSack = false
        isGemstoneSack = false
        gemstoneStackFilter = null
        isTrophySack = false
        runeItem.clear()
        gemstoneItem.clear()
        sackItem.clear()
        stackList.clear()
    }

    @HandleEvent
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        val inventoryName = event.inventoryName
        val isNewInventory = inventoryName != lastOpenedInventory
        lastOpenedInventory = inventoryName
        if (!inventory.isInside()) return
        val stacks = event.inventoryItems
        isRuneSack = inventoryName == "Runes Sack"
        isGemstoneSack = inventoryName == "Gemstones Sack"
        if (isGemstoneSack) {
            val filterLore = event.inventoryItems[GEMSTONE_FILTER_SLOT]?.getCleanLore().orEmpty()
            gemstoneFilterPattern.firstMatcher(filterLore) {
                gemstoneStackFilter = GemstoneQuality.getByNameOrNull(group("quality"))
            }
        }
        isTrophySack = inventoryName.contains("Trophy Fishing Sack")
        sackRarity = inventoryName.getTrophyRarity()
        stackList.putAll(stacks)
        SackOpenEvent(isNewInventory, event).post()
    }

    private fun String.getTrophyRarity(): TrophyRarity? = when {
        this.startsWith("Bronze") -> TrophyRarity.BRONZE
        this.startsWith("Silver") -> TrophyRarity.SILVER
        else -> null
    }

    private fun NeuInternalName.getSackPrice(stored: Int): Long {
        return getPrice(sackDisplayConfig.priceSource).toLong() * stored
    }

    private fun getGemInternalName(gemType: GemstoneType, quality: GemstoneQuality = GemstoneQuality.ROUGH) =
        "${quality.name}_${gemType.name}_GEM".toInternalName()

    private fun MutableMap.MutableEntry<Int, SafeItemStack>.processGemstoneItem(savingSacks: Boolean) {
        var gemTypeProp: GemstoneType? = null
        gemstoneItemNamePattern.matchMatcher(value.cleanName) {
            val gemName = group("gem") ?: return@matchMatcher
            gemTypeProp = GemstoneType.getByNameOrNull(gemName) ?: return@matchMatcher
        }
        val gemType = gemTypeProp ?: return
        val roughInternalName = getGemInternalName(gemType).takeIf { it.isKnownItem() } ?: return

        val gem = SackGemstone(gemType, internalName = roughInternalName)
        gem.slot = key

        gemstoneCountPattern.matchAll(value.getCleanLore()) {
            val stored = group("stored").formatInt()
            val quality: GemstoneQuality = GemstoneQuality.getByNameOrNull(
                group("quality").takeIf { it != "Amount" }?.uppercase()
                    ?: gemstoneStackFilter?.name
                    ?: return@matchAll,
            ) ?: return@matchAll

            val (multiplier, priceUpdater) = when (quality) {
                ROUGH -> Pair(1) { price: Long ->
                    gem.roughPrice = price
                    gem.rough = stored
                }

                FLAWED -> Pair(80) { price: Long ->
                    gem.flawedPrice = price
                    gem.flawed = stored
                }

                FINE -> Pair(80 * 80) { price: Long ->
                    gem.finePrice = price
                    gem.fine = stored
                }

                else -> return@matchAll
            }

            gem.stored += (stored * multiplier)
            val internalName = getGemInternalName(gemType, quality)
            val price = internalName.getSackPrice(stored)
            priceUpdater(price)
            gem.price += price
            if (savingSacks) setSackItem(internalName, stored)
            if (quality == GemstoneQuality.FINE || gemstoneStackFilter != null) gemstoneItem[value.hoverName.formattedTextCompatLeadingWhiteLessResets()] = gem
        }
    }

    private fun MutableMap.MutableEntry<Int, SafeItemStack>.processRuneItem(savingSacks: Boolean) {
        val rune = SackRune()
        numPattern.matchAll(value.getLore()) {
            val level = group("level").romanToDecimal()
            val stored = group("stored").formatInt()
            rune.stack = value
            rune.stored += stored

            when (level) {
                1 -> rune.lvl1 = stored
                2 -> rune.lvl2 = stored
                3 -> {
                    rune.slot = key
                    rune.lvl3 = stored
                    runeItem[value.hoverName.formattedTextCompatLeadingWhiteLessResets()] = rune
                }
            }
            if (savingSacks) setSackItem(value.getInternalName(), stored)
        }
    }

    private fun MutableMap.MutableEntry<Int, SafeItemStack>.processOtherItem(savingSacks: Boolean) {
        val item = SackOtherItem()
        numPattern.firstMatcher(value.getLore()) {
            val stored = group("stored").formatInt()
            val internalName = value.getInternalName().let { internalName ->
                if (ignoreInternalNamePattern.matches(internalName.asString())) {
                    NeuInternalName.fromItemNameOrNull(value.cleanName) ?: internalName
                } else {
                    internalName
                }
            }

            item.internalName = internalName
            item.colorCode = group("color")
            item.stored = group("stored").formatInt()
            item.total = group("total").formatInt()
            if (savingSacks) setSackItem(item.internalName, item.stored)

            item.price = if (isTrophySack) {
                val (resolvedFish, resolvedRarity) = TrophyFish.getByInternalNameOrNull(internalName) ?: return@firstMatcher
                val filletValue = resolvedFish.getFilletPer(resolvedRarity) * stored
                item.magmaFish = filletValue
                "MAGMA_FISH".toInternalName().getSackPrice(filletValue)
            } else {
                internalName.getSackPrice(stored).coerceAtLeast(0)
            }
            item.slot = key
            sackItem[internalName] = item
        }
    }

    fun getSacksData(savingSacks: Boolean) {
        if (savingSacks) sackData = ProfileStorageData.sackProfiles?.sackContents ?: return
        for (stackEntry in stackList) {
            when {
                isGemstoneSack -> {
                    stackEntry.processGemstoneItem(savingSacks)
                }

                isRuneSack -> {
                    stackEntry.processRuneItem(savingSacks)
                }

                else -> {
                    stackEntry.processOtherItem(savingSacks)
                }
            }
        }
        if (savingSacks) saveSackData()
    }

    var sackData = emptyMap<NeuInternalName, SackItem>()
        private set

    data class SackChange(val delta: Int, val internalName: NeuInternalName, val sacks: List<String>)

    @HandleEvent
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!event.cleanMessage.startsWith("[Sacks]")) return

        val sackAddText = event.chatComponent.siblings.firstNotNullOfOrNull { sibling ->
            sibling.hover?.string?.removeColor()?.takeIf {
                it.startsWith("Added")
            }
        }.orEmpty()
        val sackRemoveText = event.chatComponent.siblings.firstNotNullOfOrNull { sibling ->
            sibling.hover?.string?.removeColor()?.takeIf {
                it.startsWith("Removed")
            }
        }.orEmpty()

        val sackChangeText = sackAddText + sackRemoveText
        if (sackChangeText.isEmpty()) return

        val otherItemsAdded = sackAddText.contains("other items")
        val otherItemsRemoved = sackRemoveText.contains("other items")

        val sackChanges = ArrayList<SackChange>()
        sackChangePattern.findAll(sackChangeText) {
            val delta = group("delta").formatInt()
            val item = group("item")
            val sacks = group("sacks").split(", ")

            val internalName = NeuInternalName.fromItemName(item)
            sackChanges.add(SackChange(delta, internalName, sacks))
        }
        val sackEvent = SackChangeEvent(sackChanges, otherItemsAdded, otherItemsRemoved)
        updateSacks(sackEvent)
        sackEvent.post()
        if (chatConfig.hideSacksChange) {
            if (chatConfig.hideSacksChange && (!chatConfig.onlyHideSacksChangeOnGarden || IslandType.GARDEN.isInIsland())) {
                event.blockedReason = "sacks_change"
            }
        }
    }

    @HandleEvent
    private fun onNeuRepoReload(event: NeuRepositoryReloadEvent) {
        val sacksData = event.getConstant<NeuSacksJson>("sacks").sacks
        uniqueSackItems = sacksData.values.flatMap { it.contents }.toSet()
        sacks = sacksData.mapValues { it.value.contents }
        DelayedRun.runOrNextTick(::rebuildSackNameLists)
    }

    private fun rebuildSackNameLists() {
        sackListInternalNames = uniqueSackItems.map { it.asString() }.toSet()
        sackListNames = uniqueSackItems.map {
            it.itemNameWithoutColor.removeNonAsciiNonColorCode().trim().uppercase()
        }.toSet()
    }

    @HandleEvent(priority = HandleEvent.HIGH)
    private fun onProfileJoin() {
        sackData = ProfileStorageData.sackProfiles?.sackContents ?: return
    }

    private fun updateSacks(changes: SackChangeEvent) {
        sackData = ProfileStorageData.sackProfiles?.sackContents ?: return

        // if it gets added and subtracted but only 1 shows it will be outdated
        val justChanged = mutableMapOf<NeuInternalName, Int>()

        for ((delta, internalName) in changes.sackChanges) {
            if (internalName in justChanged) {
                justChanged[internalName] = (justChanged[internalName] ?: 0) + delta
            } else {
                justChanged[internalName] = delta
            }
        }

        for ((key, value) in justChanged) {
            if (sackData.containsKey(key)) {
                val oldData = sackData[key]
                var newAmount = oldData!!.amount + value
                var changed = (newAmount - oldData.amount)
                if (newAmount < 0) {
                    newAmount = 0
                    changed = 0
                }
                sackData = sackData.editCopy { this[key] = SackItem(newAmount, changed, oldData.getStatus()) }
            } else {
                val newAmount = if (value > 0) value else 0
                sackData =
                    sackData.editCopy { this[key] = SackItem(newAmount, newAmount, SackStatus.OUTDATED) }
            }
        }

        if (changes.otherItemsAdded || changes.otherItemsRemoved) {
            for ((key) in sackData) {
                if (key in justChanged) continue
                val oldData = sackData[key]
                sackData = sackData.editCopy { this[key] = SackItem(oldData!!.amount, 0, SackStatus.ALRIGHT) }
            }
        }
        saveSackData()
    }

    private fun setSackItem(item: NeuInternalName, amount: Int) {
        sackData = sackData.editCopy { this[item] = SackItem(amount, 0, SackStatus.CORRECT) }
    }

    private fun fetchSackItem(item: NeuInternalName): SackItem {
        sackData = ProfileStorageData.sackProfiles?.sackContents ?: return SackItem(0, 0, SackStatus.MISSING)

        if (sackData.containsKey(item)) {
            return sackData[item] ?: SackItem(0, 0, SackStatus.MISSING)
        }

        sackData = sackData.editCopy { this[item] = SackItem(0, 0, SackStatus.MISSING) }
        return sackData[item] ?: SackItem(0, 0, SackStatus.MISSING)
    }

    private fun saveSackData() {
        ProfileStorageData.sackProfiles?.sackContents = sackData
        SkyHanniMod.configManager.saveConfig(ConfigFileType.SACKS, "saving-data")

        SackDataUpdateEvent.post()
    }

    data class SackGemstone(
        val gemType: GemstoneType,
        var internalName: NeuInternalName = NeuInternalName.NONE,
        var rough: Int = 0,
        var flawed: Int = 0,
        var fine: Int = 0,
        var roughPrice: Long = 0,
        var flawedPrice: Long = 0,
        var finePrice: Long = 0,
    ) : AbstractSackItem() {
        val priceSum: Long
            get() = roughPrice + flawedPrice + finePrice
    }

    data class SackRune(
        var stack: SafeItemStack? = null,
        var lvl1: Int = 0,
        var lvl2: Int = 0,
        var lvl3: Int = 0,
    ) : AbstractSackItem()

    data class SackOtherItem(
        var internalName: NeuInternalName = NeuInternalName.NONE,
        var colorCode: String = "",
        var total: Int = 0,
        var magmaFish: Int = 0,
    ) : AbstractSackItem()

    abstract class AbstractSackItem(
        var stored: Int = 0,
        var price: Long = 0,
        var slot: Int = -1,
    )

    fun NeuInternalName.getAmountInSacksOrNull(): Int? =
        fetchSackItem(this).takeIf { it.statusIsCorrectOrAlright() }?.amount

    fun NeuInternalName.getAmountInSacks(): Int = getAmountInSacksOrNull() ?: 0

    fun NeuInternalName.isMissingSackItem(): Boolean {
        return fetchSackItem(this).getStatus() == SackStatus.MISSING
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestsackapi") {
            description = "Get the amount of an item in sacks according to internal feature SackAPI"
            category = CommandCategory.DEVELOPER_DEBUG
            arg("internalName", BrigadierArguments.string()) { internalName ->
                callback {
                    val arg = getArg(internalName)
                    if (sackListInternalNames.contains(arg.uppercase())) {
                        ChatUtils.chat("Sack data for $arg: ${fetchSackItem(arg.toInternalName())}")
                    } else {
                        ChatUtils.userError("That item isn't a valid sack item.")
                    }
                }
            }
        }
    }
}

data class SackItem(
    @Expose val amount: Int,
    @Expose val lastChange: Int,
    @Expose private val status: SackStatus?,
) {

    fun getStatus() = status ?: SackStatus.MISSING
    fun statusIsCorrectOrAlright() = getStatus().let { it == SackStatus.CORRECT || it == SackStatus.ALRIGHT }
}

// ideally should be correct but using alright should also be fine unless they sold their whole sacks
enum class SackStatus {
    MISSING,
    CORRECT,
    ALRIGHT,
    OUTDATED,
}
