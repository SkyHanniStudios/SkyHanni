package at.hannibal2.skyhanni.features.event.hoppity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage
import at.hannibal2.skyhanni.config.storage.ProfileSpecificStorage.CFStorage.HotspotRabbitStorage
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.repo.HoppityEggLocationsJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.HoppityInfo
import at.hannibal2.skyhanni.data.jsonobjects.repo.neu.NeuHoppityJson
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.NeuRepositoryReloadEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.hoppity.RabbitFoundEvent
import at.hannibal2.skyhanni.events.render.gui.ReplaceItemEvent
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.DisplayTableEntry
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getCleanLore
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.setLoreString
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.anyMatches
import at.hannibal2.skyhanni.utils.RegexUtils.findMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.collectWhile
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.consumeWhile
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumAllValues
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumOfPair
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.DyeCompat
import at.hannibal2.skyhanni.utils.compat.DyeCompat.Companion.isDye
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.mapToComponents
import at.hannibal2.skyhanni.utils.compat.setCustomItemName
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.primitives.WrappedStringRenderable.Companion.wrappedText
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import java.util.regex.Pattern
import kotlin.time.Duration.Companion.seconds

private typealias RabbitData = ProfileSpecificStorage.HoppityEventStats.Companion.RabbitData

@SkyHanniModule
@Suppress("LargeClass")
object HoppityCollectionStats {
    private val collectionConfig get() = CFApi.config.hoppityCollectionStats
    private val patternGroup = CFApi.patternGroup.group("collection")

    // <editor-fold desc="Patterns">
    /**
     * REGEX-TEST: (1/17) Hoppity's Collection
     * REGEX-TEST: (12/17) Hoppity's Collection
     * REGEX-TEST: Hoppity's Collection
     */
    private val pagePattern by patternGroup.pattern(
        "page.current",
        "(?:\\((?<page>\\d+)/(?<maxPage>\\d+)\\) )?Hoppity's Collection",
    )

    /**
     * REGEX-TEST: §7Duplicates Found: §a9
     * REGEX-TEST: §7Duplicates Found: §a0
     */
    private val duplicatesFoundPattern by patternGroup.pattern(
        "duplicates.found",
        "§7Duplicates Found: §a(?<duplicates>[\\d,]+)",
    )

    /**
     * REGEX-TEST: §7§8You cannot find this rabbit until you
     * REGEX-TEST: §7§8You have not found this rabbit yet!
     */
    private val rabbitNotFoundPattern by patternGroup.pattern(
        "rabbit.notfound",
        "(?:§.)+You (?:have not found this rabbit yet!|cannot find this rabbit until you)",
    )

    /**
     * WRAPPED-REGEX-TEST: "                          395/457"
     */
    private val rabbitsFoundPattern by patternGroup.pattern(
        "rabbits.found.colorless",
        "\\s+(?<current>\\d+)/(?<total>\\d+)",
    )

    /**
     * REGEX-TEST: §a✔ §7Requirement
     */
    private val requirementMet by patternGroup.pattern(
        "rabbit.requirement.met",
        "§a✔ §7Requirement",
    )

    /**
     * REGEX-TEST: §c✖ §7Requirement §e0§7/§a15
     * REGEX-TEST: §c✖ §7Requirement §e6§7/§a20
     * REGEX-TEST: §c✖ §7Requirement §e651§7/§a1,000
     */
    private val requirementNotMet by patternGroup.pattern(
        "rabbit.requirement.notmet",
        "§c✖ §7Requirement.*",
    )

    /**
     * REGEX-TEST: §c✖ §7Requirement §e0§7/§a15
     * REGEX-TEST: §c✖ §7Requirement §e6§7/§a20
     * REGEX-TEST: §c✖ §7Requirement §e651§7/§a1,000
     */
    private val requirementAmountNotMet by patternGroup.pattern(
        "rabbit.requirement.notmet.amount",
        "§c✖ §7Requirement §e(?<acquired>[\\d,]+)§7/§a(?<required>[\\d,]+)",
    )

    /**
     * REGEX-TEST: §6Factory Milestones§7.
     */
    private val factoryMilestone by RepoPattern.pattern(
        "rabbit.requirement.factory",
        "§6Factory Milestones§7.",
    )

    /**
     * REGEX-TEST: §6Shop Milestones§7.
     */
    private val shopMilestone by RepoPattern.pattern(
        "rabbit.requirement.shop",
        "§6Shop Milestones§7.",
    )

    /**
     * REGEX-TEST: §7§7Obtained by finding a §6Golden Stray
     */
    private val strayRabbit by RepoPattern.pattern(
        "rabbit.requirement.stray",
        "(?:§.)+Obtained by finding a §6Golden Stray",
    )

    /**
     * REGEX-TEST: Find 15 unique egg locations in the Deep Caverns.
     */
    private val locationRequirementDescription by patternGroup.pattern(
        "rabbit.requirement.location",
        "Find 15 unique egg locations in (?:the )?(?<location>.*)\\..*",
    )

    /**
     * REGEX-TEST: §7§2Dwarven Mines Resident
     * REGEX-TEST: §7§5Crystal Hollows Resident
     * REGEX-TEST: §7§eThe Farming Islands Resident
     * REGEX-TEST: §7§cDungeon Hub Resident
     * REGEX-TEST: §7§dThe End Resident
     * REGEX-TEST: §7§6Gold Mine Resident
     * REGEX-TEST: §7§aThe Park Resident
     * REGEX-TEST: §7§cSpider's Den Resident
     * REGEX-TEST: §7§bDeep Caverns Resident
     * REGEX-TEST: §7§cCrimson Isle Resident
     * REGEX-TEST: §7§bHub Resident
     */
    private val residentRabbitPattern by patternGroup.pattern(
        "rabbit.requirement.resident",
        "§7§.(?<island>.*) Resident",
    )

    /**
     * REGEX-TEST: §7Current Hotspot: §dThe End
     * REGEX-TEST: §7Current Hotspot: §cDungeon Hub
     */
    private val hotspotLocationPattern by patternGroup.pattern(
        "rabbit.hotspot",
        "§7Current Hotspot: §.(?<location>.*)",
    )

    /**
     * REGEX-TEST: §7Obtained by spending §6800B
     * REGEX_TEST: §7Obtained by reaching §6400B
     */
    private val milestoneRabbitLorePattern by patternGroup.pattern(
        "rabbit.milestone.lore",
        "§7Obtained by (?:reaching|spending).*",
    )
    // </editor-fold>

    private val profileStorage get() = ProfileStorageData.profileSpecific?.chocolateFactory
    private var shCountData: HoppityEggLocationsJson? = null
    private var neuCountData: HoppityInfo? = null
    private var hotspotRabbitCount = 0
    private var display = emptyList<Renderable>()
    private val loggedRabbits
        get() = profileStorage?.rabbitCounts ?: mutableMapOf()

    enum class HighlightRabbitTypes(
        private val displayName: String,
        val color: LorenzColor,
    ) {
        ABI("§2Abi", LorenzColor.DARK_GREEN),
        FACTORY("§eFactory Milestones", LorenzColor.YELLOW),
        MET("§aRequirement Met", LorenzColor.GREEN),
        NOT_MET("§cRequirement Not Met.", LorenzColor.RED),
        SHOP("§6Shop Milestones", LorenzColor.GOLD),
        STRAYS("§3Stray Rabbits", LorenzColor.DARK_AQUA),
        RESIDENTS("§bResident Rabbits §7(current island)", LorenzColor.AQUA),
        HOTSPOTS("§dHotspot Rabbits §7(current island)", LorenzColor.LIGHT_PURPLE),
        ;

        override fun toString(): String = displayName
    }

    @KSerializable
    data class LocationRabbit(
        val locationName: String,
        val loreFoundCount: Int,
        val requiredCount: Int,
    ) {
        private fun getSkyhanniFoundCount(): Int {
            val islandType = IslandType.getByNameOrNull(locationName) ?: return 0
            val foundLocations = HoppityEggLocations.getEggsIn(islandType)
            return foundLocations.size
        }

        val foundCount get() = maxOf(getSkyhanniFoundCount(), loreFoundCount)

        fun hasMetRequirements(): Boolean {
            return foundCount >= requiredCount
        }
    }

    private val locationRabbitRequirements: MutableMap<String, LocationRabbit>
        get() = profileStorage?.locationRabbitRequirements ?: mutableMapOf()

    private val residentRabbitData: MutableMap<IslandType, MutableMap<String, Boolean?>>
        get() = profileStorage?.residentRabbits ?: mutableMapOf()

    private val hotspotRabbitData: HotspotRabbitStorage?
        get() = profileStorage?.hotspotRabbitStorage?.let { storage ->
            val yearNow = SkyBlockTime.now().year
            if (storage.skyblockYear != yearNow) {
                HotspotRabbitStorage(yearNow).also {
                    profileStorage?.hotspotRabbitStorage = it
                }
            } else storage
        }

    var inInventory = false

    private val highlightConfigMap: Map<Pattern, HighlightRabbitTypes> = mapOf(
        factoryMilestone to HighlightRabbitTypes.FACTORY,
        requirementMet to HighlightRabbitTypes.MET,
        requirementNotMet to HighlightRabbitTypes.NOT_MET,
        shopMilestone to HighlightRabbitTypes.SHOP,
        strayRabbit to HighlightRabbitTypes.STRAYS,
    )

    private fun SafeItemStack.isMilestoneRabbit(): Boolean =
        this.getLore().any { milestoneRabbitLorePattern.matches(it) }

    private fun missingRabbitStackNeedsFix(stack: SafeItemStack): Boolean =
        stack.hoverName.formattedTextCompatLeadingWhiteLessResets()
            .isNotEmpty() && stack.isDye() && (stack.isDye(8) || stack.isMilestoneRabbit())

    private val replacementCache: MutableMap<String, SafeItemStack> = mutableMapOf()

    @HandleEvent
    private fun replaceItem(event: ReplaceItemEvent) {
        if (!inInventory || replacementCache.isEmpty()) return
        if (!event.hasItem) return
        replacementCache[event.originalItem.hoverName.formattedTextCompatLeadingWhiteLessResets()]?.let { event.replace(it) }
    }

    private fun reCalcHotspotCount() {
        val shCountData = shCountData ?: return
        val neuCountData = neuCountData ?: return
        hotspotRabbitCount = 0
        hotspotRabbitCount += neuCountData.rarities.values.sumOf { it.rabbits.size }

        // Milestone rabbits cannot have hotspots
        hotspotRabbitCount -= shCountData.chocolateShopMilestones.size
        hotspotRabbitCount -= shCountData.chocolateFactoryMilestones.size
        // Resident rabbits cannot have hotspots
        hotspotRabbitCount -= shCountData.residentLocations.values.sumOf { it.size }
        // Stray rabbits (El Dorado, Fish the Rabbit) cannot have hotspots
        hotspotRabbitCount -= 2
        // Abi does not have a hotspot
        hotspotRabbitCount -= 1
    }

    @HandleEvent
    private private suspend fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<HoppityEggLocationsJson>("HoppityEggLocations")
        for ([island, residents] in data.residentLocations) {
            val storageSet = residentRabbitData.getOrPut(island) { mutableMapOf() }
            // Only add residents that are not already in the storage set
            if (storageSet.size == residents.size) continue
            residents.filter { !storageSet.containsKey(it) }.forEach { resident ->
                storageSet[resident] = null
            }
            residentRabbitData[island] = storageSet
        }
        shCountData = data
        reCalcHotspotCount()
    }

    @HandleEvent
    private private suspend fun onNeuRepoReload(event: NeuRepositoryReloadEvent) {
        val data = event.getConstant<NeuHoppityJson>("hoppity").hoppity
        neuCountData = data
        reCalcHotspotCount()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!pagePattern.matches(event.inventoryName)) {
            // Clear highlight cache in case options are toggled
            highlightMap.clear()
            return
        }

        event.inventoryItems.values.filter(::missingRabbitStackNeedsFix).forEach { stack ->
            val rarity = HoppityApi.rarityByRabbit(stack.hoverName.formattedTextCompatLeadingWhiteLessResets())
            // Add NBT for the dye color itself
            val newItemStack = if (collectionConfig.rarityDyeRecolor) DyeCompat.createDyeStack(
                when (rarity) {
                    LorenzRarity.COMMON -> 7 // Light gray dye
                    LorenzRarity.UNCOMMON -> 10 // Lime dye
                    LorenzRarity.RARE -> 4 // Lapis lazuli
                    LorenzRarity.EPIC -> 5 // Purple dye
                    LorenzRarity.LEGENDARY -> 14 // Orange dye
                    LorenzRarity.MYTHIC -> 13 // Magenta dye
                    LorenzRarity.DIVINE -> 12 // Light blue dye
                    LorenzRarity.SPECIAL -> 1 // Rose Red - Covering bases for future (?)
                    else -> return
                },
            )
            else stack

            val newLore = if (!collectionConfig.descriptiveMilestones) stack.getLore()
            else buildDescriptiveMilestoneLore(stack)

            newItemStack.setLoreString(newLore)
            newItemStack.setCustomItemName(stack.hoverName.formattedTextCompatLeadingWhiteLessResets())
            replacementCache[stack.hoverName.formattedTextCompatLeadingWhiteLessResets()] = newItemStack
        }

        inInventory = true
        if (collectionConfig.enabled) {
            DelayedRun.runOrNextTick {
                display = event.buildDisplay()
            }
        }

        if (collectionConfig.showResidentSummary) {
            for ([_, stack] in event.inventoryItems) setResidentDataFromStack(stack)
        }

        if (collectionConfig.showHotspotSummary) {
            for ([_, stack] in event.inventoryItems) setHotspotDataFromStack(stack)
        }

        if (collectionConfig.highlightRabbits.isNotEmpty()) {
            for ([_, stack] in event.inventoryItems) stack.filterRabbitToHighlight()
        }
    }

    private fun buildDescriptiveMilestoneLore(itemStack: SafeItemStack): List<String> {
        val existingLore = itemStack.getLore().toMutableList()
        var replaceIndex: Int? = null
        var milestoneType: HoppityEggType = HoppityEggType.BREAKFAST

        if (factoryMilestone.anyMatches(existingLore)) {
            milestoneType = HoppityEggType.CHOCOLATE_FACTORY_MILESTONE
            replaceIndex = existingLore.indexOfFirst { loreMatch -> factoryMilestone.matches(loreMatch) }
        } else if (shopMilestone.anyMatches(existingLore)) {
            milestoneType = HoppityEggType.CHOCOLATE_SHOP_MILESTONE
            replaceIndex = existingLore.indexOfFirst { loreMatch -> shopMilestone.matches(loreMatch) }
        }

        replaceIndex?.let {
            CFApi.milestoneByRabbit(itemStack.hoverName.formattedTextCompatLeadingWhiteLessResets())?.let {
                val displayAmount = it.amount.shortFormat()
                val operationFormat = when (milestoneType) {
                    HoppityEggType.CHOCOLATE_SHOP_MILESTONE -> "spending"
                    HoppityEggType.CHOCOLATE_FACTORY_MILESTONE -> "reaching"
                    else -> "" // Never happens
                }

                // List indexing is weird
                existingLore[replaceIndex - 1] = "§7Obtained by $operationFormat §6$displayAmount"
                existingLore[replaceIndex] = "§7all-time §6Chocolate."
                return existingLore
            }
        }

        return existingLore
    }

    private fun String.takeIfKnownRabbit(): String? = takeIf { HoppityCollectionData.isKnownRabbit(it) }

    private fun setResidentDataFromStack(stack: SafeItemStack) {
        val lore = stack.getLore()
        if (lore.isEmpty()) return

        residentRabbitPattern.firstMatcher(lore) {
            val island = IslandType.getByNameOrNull(group("island")) ?: return@firstMatcher
            stack.cleanName.takeIfKnownRabbit()?.let { residentName ->
                residentRabbitData.getOrPut(island) {
                    mutableMapOf()
                }[residentName] = !rabbitNotFoundPattern.anyMatches(lore)
            }
        }
    }

    private fun setHotspotDataFromStack(stack: SafeItemStack) {
        val lore = stack.getLore()
        if (lore.isEmpty()) return

        val hotspotData = hotspotRabbitData ?: return
        hotspotLocationPattern.firstMatcher(lore) {
            val location = IslandType.getByNameOrNull(group("location")) ?: return@firstMatcher
            stack.cleanName.takeIfKnownRabbit()?.let { rabbitName ->
                hotspotData.hotspotRabbits.getOrPut(location) {
                    mutableMapOf()
                }[rabbitName] = !rabbitNotFoundPattern.anyMatches(lore)
            }
        }
    }

    private fun SafeItemStack.filterRabbitToHighlight() {
        val lore = getLore()

        if (lore.isEmpty()) return
        if (!rabbitNotFoundPattern.anyMatches(lore) && !collectionConfig.highlightFoundRabbits) return

        if (highlightMap.containsKey(hoverName.formattedTextCompatLeadingWhiteLessResets())) return

        if (hoverName.formattedTextCompatLeadingWhiteLessResets() == "§aAbi" && collectionConfig.highlightRabbits.contains(
                HighlightRabbitTypes.ABI,
            )
        ) {
            highlightMap[hoverName.formattedTextCompatLeadingWhiteLessResets()] = HighlightRabbitTypes.ABI.color
            return
        }

        // cache rabbits until collection is closed
        for ([pattern, rabbitType] in highlightConfigMap) {
            if (pattern.anyMatches(lore) && collectionConfig.highlightRabbits.contains(rabbitType)) {
                highlightMap[hoverName.formattedTextCompatLeadingWhiteLessResets()] = rabbitType.color
                break
            }
        }

        residentRabbitPattern.firstMatcher(lore) {
            val island = IslandType.getByNameOrNull(group("island")) ?: return@firstMatcher
            if (island.isInIsland() && collectionConfig.highlightRabbits.contains(HighlightRabbitTypes.RESIDENTS)) {
                highlightMap[hoverName.formattedTextCompatLeadingWhiteLessResets()] = HighlightRabbitTypes.RESIDENTS.color
            }
        }

        hotspotLocationPattern.firstMatcher(lore) {
            val island = IslandType.getByNameOrNull(group("location")) ?: return@firstMatcher
            if (island.isInIsland() && collectionConfig.highlightRabbits.contains(HighlightRabbitTypes.HOTSPOTS)) {
                highlightMap[hoverName.formattedTextCompatLeadingWhiteLessResets()] = HighlightRabbitTypes.HOTSPOTS.color
            }
        }
    }

    private val highlightMap = mutableMapOf<String, LorenzColor>()

    @HandleEvent
    private fun onInventoryClose() {
        inInventory = false
        display = emptyList()
        replacementCache.clear()
    }

    @HandleEvent
    private fun onChestGuiRender() {
        if (!inInventory || !collectionConfig.enabled) return

        collectionConfig.position.renderRenderables(
            display,
            extraSpace = 5,
            posLabel = "Hoppity's Collection Stats",
        )
    }

    @HandleEvent
    private fun onBackgroundDrawn() {
        if (!inInventory || collectionConfig.highlightRabbits.isEmpty()) return

        for (slot in InventoryUtils.getItemsInOpenChest()) {
            val name = slot.item.hoverName.formattedTextCompatLeadingWhiteLessResets()

            if (name.isEmpty()) continue
            highlightMap[name]?.let {
                slot.highlight(it)
            }
        }
    }

    private fun addHotspotRabbitsInformationToHud(newList: MutableList<Renderable>) {
        if (!collectionConfig.showHotspotSummary || !HoppityApi.isHoppityEvent()) return
        val hotspotRabbitData = hotspotRabbitData ?: return

        val totalHotspotCount = hotspotRabbitData.hotspotRabbits.values.sumOf { it.size }
        val foundHotspotCount = hotspotRabbitData.hotspotRabbits.values.sumOf {
            it.values.count { found ->
                found == true
            }
        }

        val tips: List<String> = buildList {
            addAll(
                hotspotRabbitData.hotspotRabbits.map { [island, residents] ->
                    val foundResidents = residents.values.count { it == true }
                    val totalResidents = residents.size
                    val islandName = island.displayName
                    val color = if (foundResidents == totalResidents) "§a" else "§c"
                    val foundFormat = foundResidents.toString()
                    "$islandName: $color$foundFormat§7/§a$totalResidents"
                },
            )
            if (totalHotspotCount < hotspotRabbitCount) {
                add("")
                add("§cScroll through all pages to refresh hotspot rabbit data")
            }
        }

        newList.add(
            Renderable.hoverTips(
                Renderable.wrappedText(
                    "§dHotspot Rabbits§7: §a$foundHotspotCount§7/§a$totalHotspotCount",
                    setWidth = 200,
                ),
                tips,
            ),
        )
    }

    private fun addResidentRabbitsInformationToHud(newList: MutableList<Renderable>) {
        if (!collectionConfig.showResidentSummary) return

        val totalResidentRabbitsCount = residentRabbitData.values.sumOf { it.size }
        val foundResidentRabbitsCount = residentRabbitData.values.sumOf {
            it.values.count { found ->
                found == true
            }
        }
        val indeterminateResidentRabbitsCount = residentRabbitData.values.sumOf {
            it.values.count { found ->
                found == null
            }
        }

        val tips: List<String> = buildList {
            addAll(
                residentRabbitData.map { [island, residents] ->
                    val foundResidents = residents.values.count { it == true }
                    val totalResidents = residents.size
                    val indeterminateResidents = residents.values.count { it == null }
                    val islandName = island.displayName
                    val color = if (foundResidents == totalResidents) "§a" else "§c"
                    val foundFormat =
                        if (indeterminateResidents > 0) "???"
                        else foundResidents.toString()
                    "$islandName: $color$foundFormat§7/§a$totalResidents"
                },
            )
            if (indeterminateResidentRabbitsCount > 0) {
                add("")
                add("§cScroll through all pages to refresh resident rabbit data")
            }
        }

        newList.add(
            Renderable.hoverTips(
                Renderable.wrappedText(
                    "§6Resident Rabbits§7: §a$foundResidentRabbitsCount§7/§a$totalResidentRabbitsCount",
                    setWidth = 200,
                ),
                tips,
            ),
        )

    }

    private fun addLocationRequirementRabbitsToHud(newList: MutableList<Renderable>) {
        if (!collectionConfig.showLocationRequirementsRabbits) return
        val missingLocationRabbits = locationRabbitRequirements.values.filter { !it.hasMetRequirements() }

        val tips = locationRabbitRequirements.map { [name, rabbit] ->
            "$name §7(§e${rabbit.locationName}§7): ${
                if (rabbit.hasMetRequirements()) "§a" else "§c"
            }${rabbit.foundCount}§7/§a${rabbit.requiredCount}"
        }

        newList.add(
            Renderable.hoverTips(
                if (missingLocationRabbits.isEmpty()) {
                    Renderable.wrappedText("§aFound enough eggs in all locations", setWidth = 200)
                } else {
                    Renderable.wrappedText(
                        "§cMissing Locations§7:§c " + missingLocationRabbits.joinToString("§7, §c") {
                            it.locationName
                        },
                        setWidth = 200,
                    )
                },
                tips,
            ),
        )
    }

    private fun InventoryFullyOpenedEvent.buildDisplay(): MutableList<Renderable> {
        logRabbits(inventoryItems)

        val newList = mutableListOf<Renderable>()
        newList.addString("§eHoppity Rabbit Collection§f:")
        newList.add(RenderableUtils.fillTable(getRabbitStatsFormat(), padding = 5))

        addLocationRequirementRabbitsToHud(newList)
        addResidentRabbitsInformationToHud(newList)
        addHotspotRabbitsInformationToHud(newList)

        val loggedRabbitCount = loggedRabbits.size
        val foundRabbitCount = getFoundRabbitsFromHypixel() ?: run {
            newList.addString("")
            newList.addString("§cError: Failed to read rabbit progress from the inventory.")
            return newList
        }

        if (loggedRabbitCount < foundRabbitCount) {
            newList.addString("")
            newList.add(
                Renderable.wrappedText(
                    "§cPlease Scroll through \n" + "§call pages!",
                    setWidth = 200,
                ),
            )
        }
        return newList
    }

    fun getTypeCountSnapshot(): RabbitData {
        val [uniqueCount, duplicateCount] = RabbitCollectionRarity.entries.sumOfPair(
            selector = { rarity ->
                val foundOfRarity = loggedRabbits.filterKeys {
                    HoppityCollectionData.getRarity(it) == rarity
                }
                val uniquesFound = foundOfRarity.size
                val duplicates = foundOfRarity.values.sum() - uniquesFound
                uniquesFound to duplicates
            },
            resultConverter = Double::toInt,
        )

        return RabbitData(
            uniques = uniqueCount,
            dupes = duplicateCount,
            strays = profileStorage?.strayTracker?.straysCaught?.sumAllValues()?.toInt() ?: 0,
        )
    }

    private fun getRabbitStatsFormat(): MutableList<DisplayTableEntry> {
        var totalUniquesFound = 0
        var totalDuplicates = 0
        var totalChocolatePerSecond = 0
        var totalChocolateMultiplier = 0.0

        val table = mutableListOf<DisplayTableEntry>()
        for (rarity in RabbitCollectionRarity.entries) {
            val isTotal = rarity == RabbitCollectionRarity.TOTAL

            val foundOfRarity = loggedRabbits.filterKeys {
                HoppityCollectionData.getRarity(it) == rarity
            }

            val title = "${rarity.displayName} Rabbits"
            val uniquesFound = foundOfRarity.size
            val duplicates = foundOfRarity.values.sum() - uniquesFound

            val chocolateBonuses = foundOfRarity.keys.map {
                HoppityCollectionData.getChocolateBonuses(it)
            }

            val chocolatePerSecond = chocolateBonuses.sumOf { it.chocolate }
            val chocolateMultiplier = chocolateBonuses.sumOf { it.multiplier }

            if (hasFoundRabbit("Sigma") && rarity == RabbitCollectionRarity.MYTHIC) {
                totalChocolatePerSecond += uniquesFound * 5
            }

            if (!isTotal) {
                totalUniquesFound += uniquesFound
                totalDuplicates += duplicates
                totalChocolatePerSecond += chocolatePerSecond
                totalChocolateMultiplier += chocolateMultiplier
            }

            val displayFound = if (isTotal) totalUniquesFound else uniquesFound
            val displayTotal = if (isTotal) {
                HoppityCollectionData.knownRabbitCount
            } else {
                HoppityCollectionData.knownRabbitsOfRarity(rarity)
            }
            val displayDuplicates = if (isTotal) totalDuplicates else duplicates
            val displayChocolatePerSecond = if (isTotal) totalChocolatePerSecond else chocolatePerSecond
            val displayChocolateMultiplier = if (isTotal) totalChocolateMultiplier else chocolateMultiplier

            val hover = buildList {
                add(title)
                add("")
                add("§7Unique Rabbits: §a$displayFound§7/§a$displayTotal")
                add("§7Duplicate Rabbits: §a$displayDuplicates")
                add("§7Total Rabbits Found: §a${displayFound + displayDuplicates}")
                add("")
                add("§7Chocolate Per Second: §a${displayChocolatePerSecond.addSeparators()}")
                add("§7Chocolate Multiplier: §a${displayChocolateMultiplier.roundTo(3)}")
            }
            table.add(
                DisplayTableEntry(
                    title.asComponent(),
                    "§a$displayFound§7/§a$displayTotal".asComponent(),
                    displayTotal.toDouble(),
                    rarity.item,
                    hover.mapToComponents(),
                ),
            )
        }
        return table
    }

    fun getRabbitCount(name: String): Int = name.removeColor().run {
        takeIfKnownRabbit().let { loggedRabbits[this] } ?: 0
    }

    @HandleEvent(priority = HandleEvent.LOWEST)
    private fun onRabbitFound(event: RabbitFoundEvent) {
        DelayedRun.runDelayed(1.seconds) {
            val rabbit = event.rabbitName.removeColor().takeIfKnownRabbit() ?: return@runDelayed
            loggedRabbits.addOrPut(rabbit, 1)
            residentRabbitData.entries.firstOrNull { [_, residentMap] ->
                residentMap.any { it.key == rabbit && (it.value == false || it.value == null) }
            }?.also { [_, residentMap] ->
                residentMap[rabbit] = true
            }
            hotspotRabbitData?.let { storage ->
                storage.hotspotRabbits.entries.firstOrNull { [_, hotspotMap] ->
                    hotspotMap.any { it.key == rabbit && (it.value == false || it.value == null) }
                }?.also { [_, hotspotMap] ->
                    hotspotMap[rabbit] = true
                }
            }
        }
    }

    // Gets the found rabbits according to the Hypixel progress bar
    // used to make sure that mod data is synchronized with Hypixel
    private fun InventoryFullyOpenedEvent.getFoundRabbitsFromHypixel(): Int? =
        inventoryItems.values.firstNotNullOfOrNull { item ->
            rabbitsFoundPattern.firstMatcher(item.getCleanLore()) {
                group("current").formatInt()
            }
        }

    private fun saveLocationRabbit(rabbitName: String, lore: List<String>) {
        val iterator = lore.iterator()

        val requirement = iterator.consumeWhile { line ->
            val requirementMet = requirementMet.matches(line)
            if (requirementMet) Pair(15, 15) // This is kind of hardcoded?
            else requirementAmountNotMet.findMatcher(line) {
                group("acquired").formatInt() to group("required").formatInt()
            }
        } ?: return

        val requirementDescriptionCollate = iterator.collectWhile { line ->
            line.isNotEmpty()
        }.joinToString(" ") { it.removeColor() }

        val location = locationRequirementDescription.findMatcher(requirementDescriptionCollate) {
            group("location")
        } ?: return

        locationRabbitRequirements[rabbitName] = LocationRabbit(location, requirement.first, requirement.second)
    }

    private fun logRabbits(inventoryItems: Map<Int, SafeItemStack>) {
        for (item in inventoryItems.values) {
            val itemName = item.cleanName.takeIfKnownRabbit() ?: continue

            val itemLore = item.getLore()
            saveLocationRabbit(itemName, itemLore)

            val found = !rabbitNotFoundPattern.anyMatches(itemLore)

            if (!found) {
                // if the config has wrong data, remove it
                loggedRabbits.remove(itemName)
                continue
            }

            val duplicates = duplicatesFoundPattern.firstMatcher(itemLore) {
                group("duplicates").formatInt()
            } ?: 0

            loggedRabbits[itemName] = duplicates + 1
        }
    }

    fun hasFoundRabbit(rabbit: String): Boolean = loggedRabbits.containsKey(rabbit)

    enum class RabbitCollectionRarity(
        val displayName: String,
        val item: NeuInternalName,
    ) {
        COMMON("§fCommon", "STAINED_GLASS".toInternalName()),
        UNCOMMON("§aUncommon", "STAINED_GLASS-5".toInternalName()),
        RARE("§9Rare", "STAINED_GLASS-11".toInternalName()),
        EPIC("§5Epic", "STAINED_GLASS-10".toInternalName()),
        LEGENDARY("§6Legendary", "STAINED_GLASS-1".toInternalName()),
        MYTHIC("§dMythic", "STAINED_GLASS-6".toInternalName()),
        DIVINE("§bDivine", "STAINED_GLASS-3".toInternalName()),
        TOTAL("§cTotal", "STAINED_GLASS-14".toInternalName()),
        ;

        companion object {
            fun fromDisplayName(displayName: String) = entries.firstOrNull { it.name == displayName }
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        val bp = "inventory.chocolateFactory"
        mapOf(
            "$bp.hoppityCollectionStats" to "$bp.hoppityCollectionStats.enabled",
            "$bp.hoppityStatsPosition" to "$bp.hoppityCollectionStats.position",
            "$bp.highlightFoundRabbits" to "$bp.hoppityCollectionStats.highlightFoundRabbits",
            "$bp.highlightRabbits" to "$bp.hoppityCollectionStats.highlightRabbits",
            "$bp.rarityDyeRecolor" to "$bp.hoppityCollectionStats.rarityDyeRecolor",
            "$bp.showLocationRequirementsRabbitsInHoppityStats" to "$bp.hoppityCollectionStats.showLocationRequirementsRabbits",
            "$bp.showResidentSummaryInHoppityStats" to "$bp.hoppityCollectionStats.showResidentSummary",
            "$bp.showHotspotSummaryInHoppityStats" to "$bp.hoppityCollectionStats.showHotspotSummary",
        ).forEach { [oldPath, newPath] ->
            event.move(67, oldPath, newPath)
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        // bugfix for some weird potential user errors (e.g. if users play on alpha and get rabbits)
        event.registerBrigadier("shresetsavedrabbits") {
            description = "Resets the saved rabbits on this profile."
            category = CommandCategory.USERS_RESET
            simpleCallback {
                loggedRabbits.clear()
                ChatUtils.chat("Reset saved rabbit data.")
            }
        }
    }
}
