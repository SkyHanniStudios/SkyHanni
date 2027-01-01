package at.hannibal2.skyhanni.features.garden.composter

import at.hannibal2.skyhanni.api.GetFromSackApi
import at.hannibal2.skyhanni.api.ItemBuyApi.createBuyTipLine
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.data.SackApi.getAmountInSacksOrNull
import at.hannibal2.skyhanni.data.SackApi.isMissingSackItem
import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.data.garden.ComposterUpgradesData
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenJson
import at.hannibal2.skyhanni.data.model.ComposterUpgrade
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.IslandJoinEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.features.garden.composter.ComposterApi.getLevel
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValue
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils.getAmountInInventory
import at.hannibal2.skyhanni.utils.ItemPriceUtils.formatCoin
import at.hannibal2.skyhanni.utils.ItemPriceUtils.formatCoinWithBrackets
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemNameCompact
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.NONE
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.NeuItems.getItemStack
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.romanToDecimalIfNecessary
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addNotNull
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sortedDesc
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addVerticalSpacer
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.addRenderableButton
import at.hannibal2.skyhanni.utils.renderables.addLine
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.world.inventory.Slot
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Display while in the composter inventory
 */
@SkyHanniModule
object ComposterOverlay {
    private var displayDirty = false
    private var organicMatterFactors: Map<NeuInternalName, Double> = emptyMap()
    private var fuelFactors: Map<NeuInternalName, Double> = emptyMap()
    private var organicMatter: Map<NeuInternalName, Double> = emptyMap()

    private val config get() = GardenApi.config.composters
    private var organicMatterDisplay: Renderable? = null
    private var fuelExtraDisplay: Renderable? = null

    private var currentTimeType = TimeType.HOUR
    private val composterInventory = InventoryDetector { ComposterUpgradesData.composterInventoryPattern }
    private val composterUpgradesInventory = InventoryDetector { ComposterUpgradesData.composterUpgradesInventoryPattern }
    private var extraComposterUpgrade: ComposterUpgrade? = null
    private var previewSlot: Slot? = null
    private var maxLevel = false
    private var lastAttemptTime = SimpleTimeMark.farPast()

    val inInventory get() = composterInventory.isInside() || composterUpgradesInventory.isInside()

    private var testOffset = 0

    var currentOrganicMatterItem: NeuInternalName?
        get() = GardenApi.storage?.composterCurrentOrganicMatterItem
        private set(value) {
            GardenApi.storage?.composterCurrentOrganicMatterItem = value
        }

    var currentFuelItem: NeuInternalName?
        get() = GardenApi.storage?.composterCurrentFuelItem
        private set(value) {
            GardenApi.storage?.composterCurrentFuelItem = value
        }

    private val COMPOST = "COMPOST".toInternalName()
    private val BIOFUEL = "BIOFUEL".toInternalName()
    private val VOLTA = "VOLTA".toInternalName()
    private val OIL_BARREL = "OIL_BARREL".toInternalName()

    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (!isEnabled() || !event.isWidget(COMPOSTER)) return
        displayDirty = true
    }

    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onHoveredSlotChange() {
        if (extraComposterUpgrade == null) return
        DelayedRun.runNextTick {
            if (ToolTipData.lastSlot === previewSlot) return@runNextTick
            extraComposterUpgrade = null
            displayDirty = true
        }
    }

    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onInventoryFullyOpened() {
        if (inInventory) displayDirty = true
    }

    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onToolTip(event: ToolTipTextEvent) {
        if (!composterUpgradesInventory.isInside()) return
        for (upgrade in ComposterUpgrade.entries) {
            val name = event.itemStack.cleanName
            if (name.contains(upgrade.displayName)) {
                maxLevel = ComposterUpgradesData.composterUpgradePattern.matchMatcher(name) {
                    group("level")?.romanToDecimalIfNecessary() ?: 0
                } == 25
                extraComposterUpgrade = upgrade
                previewSlot = event.slot
                displayDirty = true
                return
            }
        }
        if (extraComposterUpgrade != null) {
            extraComposterUpgrade = null
            maxLevel = false
        }
        displayDirty = true
    }

    private fun update() {
        if (!isEnabled()) return
        val composterUpgrades = ComposterApi.composterUpgrades ?: return
        if (composterUpgrades.isEmpty()) {
            Renderable.text("§cOpen Composter Upgrades!").let {
                organicMatterDisplay = it
                fuelExtraDisplay = it
            }
            return
        }
        if (organicMatterFactors.isEmpty()) {
            organicMatterDisplay = Renderable.vertical {
                addString("§cSkyHanni composter error:")
                addString("§cRepo data not loaded!")
                addString("§7(organicMatterFactors is empty)")
            }
            return
        }
        if (fuelFactors.isEmpty()) {
            organicMatterDisplay = Renderable.vertical {
                addString("§cSkyHanni composter error:")
                addString("§cRepo data not loaded!")
                addString("§7(fuelFactors is empty)")
            }
            return
        }
        if (currentOrganicMatterItem.let { it !in organicMatterFactors.keys && it != NONE }) {
            currentOrganicMatterItem = NONE
        }
        if (currentFuelItem.let { it !in fuelFactors.keys && it != NONE }) currentFuelItem = NONE

        if (composterInventory.isInside()) {
            organicMatterDisplay = drawOrganicMatterDisplay()
            fuelExtraDisplay = drawFuelExtraDisplay()
        } else if (this.composterUpgradesInventory.isInside()) {
            organicMatterDisplay = drawUpgradeStats()
            fuelExtraDisplay = null
        }
    }

    private fun preview(upgrade: ComposterUpgrade?): Renderable =
        if (upgrade == null) {
            Renderable.text("§7Preview: Nothing")
        } else {
            val level = upgrade.getLevel(null)
            val nextLevel = if (maxLevel) "§6§lMAX" else "§c➜ §a" + (level + 1)
            val displayName = upgrade.displayName
            Renderable.text("§7Preview §a$displayName§7: §a$level $nextLevel")
        }

    private fun drawUpgradeStats(): Renderable {
        val upgrade = if (!maxLevel) extraComposterUpgrade else null

        val maxOrganicMatter = ComposterApi.maxOrganicMatter(null)
        val maxOrganicMatterPreview = ComposterApi.maxOrganicMatter(upgrade)

        val matterPer = ComposterApi.organicMatterRequiredPer(null)
        val matterPerPreview = ComposterApi.organicMatterRequiredPer(upgrade)

        val organicMatterFormat = format(maxOrganicMatter, matterPer, upgrade, maxOrganicMatterPreview, matterPerPreview)

        val maxFuel = ComposterApi.maxFuel(null)
        val maxFuelPreview = ComposterApi.maxFuel(upgrade)

        val fuelRequiredPer = ComposterApi.fuelRequiredPer(null)
        val fuelRequiredPerPreview = ComposterApi.fuelRequiredPer(upgrade)

        val fuelFormat = format(maxFuel, fuelRequiredPer, upgrade, maxFuelPreview, fuelRequiredPerPreview)

        return Renderable.vertical {
            add(preview(extraComposterUpgrade))
            addVerticalSpacer()
            addNotNull(profitDisplay())
            addString(
                "§eOrganic Matter §7empty in §b$organicMatterFormat",
                tips = listOf(
                    "§7The full §eOrganic Matter §7storage would",
                    "§7become empty with your Composter Speed",
                    "§7in $organicMatterFormat",
                ),
            )
            addString(
                "§2Fuel §7empty in $fuelFormat",
                tips = listOf(
                    "§7The full §2Fuel §7storage would",
                    "§7become empty with your Composter Speed",
                    "§7in $fuelFormat",
                ),
            )
        }
    }

    private fun format(max: Int, per: Double, upgrade: ComposterUpgrade?, maxPreview: Int, perPreview: Double): String {
        val matterMaxDuration = ComposterApi.timePerCompost(null) * floor(max / per)
        val matterMaxDurationPreview =
            ComposterApi.timePerCompost(upgrade) * floor(maxPreview / perPreview)

        val format = formatTime(matterMaxDuration)
        val formatPreview = if (matterMaxDuration != matterMaxDurationPreview) " §c➜ " + formatTime(matterMaxDurationPreview) else ""

        return "$format$formatPreview"
    }

    private fun formatTime(duration: Duration) = "§b" + duration.format(maxUnits = 2)

    private fun drawOrganicMatterDisplay(): Renderable {
        val maxOrganicMatter = ComposterApi.maxOrganicMatter(if (maxLevel) null else extraComposterUpgrade)
        val currentOrganicMatter = ComposterApi.getOrganicMatter()
        val missingOrganicMatter = (maxOrganicMatter - currentOrganicMatter).toDouble()

        return Renderable.vertical {
            addString("§7Items needed to fill §eOrganic Matter")
            val fillList = fillList(organicMatterFactors, missingOrganicMatter, testOffset) {
                currentOrganicMatterItem = it
                displayDirty = true
            }
            if (currentOrganicMatterItem == NONE) {
                currentOrganicMatterItem = fillList
                displayDirty = true
            }
        }
    }

    private fun drawFuelExtraDisplay() = Renderable.vertical {
        addNotNull(profitDisplay())
        if (!composterInventory.isInside()) return@vertical
        addString("§7Items needed to fill §2Fuel")
        val maxFuel = ComposterApi.maxFuel(null)
        val currentFuel = ComposterApi.getFuel()
        val missingFuel = (maxFuel - currentFuel).toDouble()
        val fillList = fillList(fuelFactors, missingFuel) {
            currentFuelItem = it
            displayDirty = true
        }
        if (currentFuelItem == NONE) {
            currentFuelItem = fillList
            displayDirty = true
        }
    }

    private fun profitDisplay(): Renderable? {
        val organicMatterItem = currentOrganicMatterItem ?: return null
        val fuelItem = currentFuelItem ?: return null
        if (organicMatterItem == NONE || fuelItem == NONE) return null

        val timePerCompost = ComposterApi.timePerCompost(null)
        val upgrade = if (maxLevel) null else extraComposterUpgrade
        val timePerCompostPreview = ComposterApi.timePerCompost(upgrade)
        val format = timePerCompost.format()
        val formatPreview =
            if (timePerCompostPreview != timePerCompost) " §c➜ §b" + timePerCompostPreview.format() else ""

        val timeText = currentTimeType.display.lowercase()
        val timeMultiplier = if (currentTimeType != TimeType.COMPOST) {
            (currentTimeType.multiplier * 1000.0 / (timePerCompost.inWholeMilliseconds))
        } else 1.0
        val timeMultiplierPreview = if (currentTimeType != TimeType.COMPOST) {
            (currentTimeType.multiplier * 1000.0 / (timePerCompostPreview.inWholeMilliseconds))
        } else 1.0

        val multiDropFactor = ComposterApi.multiDropChance(null) + 1
        val multiDropFactorPreview = ComposterApi.multiDropChance(upgrade) + 1
        val multiplier = multiDropFactor * timeMultiplier
        val multiplierPreview = multiDropFactorPreview * timeMultiplierPreview
        val compostPerTitlePreview =
            if (multiplier != multiplierPreview) " §c➜ §e" + multiplierPreview.roundTo(2) else ""
        val compostPerTitle =
            if (currentTimeType == TimeType.COMPOST) "Compost factor" else "Composts per $timeText"

        val organicMatterPrice = getPrice(organicMatterItem)
        val organicMatterFactor = organicMatterFactors[organicMatterItem] ?: 1.0

        val organicMatterRequired = ComposterApi.organicMatterRequiredPer(null)
        val organicMatterRequiredPreview = ComposterApi.organicMatterRequiredPer(upgrade)

        val organicMatterPricePer = organicMatterPrice * (organicMatterRequired / organicMatterFactor)
        val organicMatterPricePerPreview = organicMatterPrice * (organicMatterRequiredPreview / organicMatterFactor)

        val fuelPrice = getPrice(fuelItem)
        val fuelFactor = fuelFactors[fuelItem] ?: 1.0

        val fuelRequired = ComposterApi.fuelRequiredPer(null)
        val fuelRequiredPreview = ComposterApi.fuelRequiredPer(upgrade)

        val fuelPricePer = fuelPrice * (fuelRequired / fuelFactor)
        val fuelPricePerPreview = fuelPrice * (fuelRequiredPreview / fuelFactor)

        val totalCost = (fuelPricePer + organicMatterPricePer) * timeMultiplier
        val totalCostPreview = (fuelPricePerPreview + organicMatterPricePerPreview) * timeMultiplierPreview

        val materialCostFormatPreview =
            if (totalCost != totalCostPreview) " §c➜ §6" + totalCostPreview.shortFormat() else ""

        val priceCompost = COMPOST.getPrice()
        val profit = ((priceCompost * multiDropFactor) - (fuelPricePer + organicMatterPricePer)) * timeMultiplier
        val profitPreview =
            ((priceCompost * multiDropFactorPreview) - (fuelPricePerPreview + organicMatterPricePerPreview)) * timeMultiplierPreview

        val profitFormatPreview = if (profit != profitPreview) " §c➜ §6" + profitPreview.shortFormat() else ""

        return Renderable.vertical {
            addRenderableButton<TimeType>(
                "Display",
                current = currentTimeType,
                onChange = {
                    currentTimeType = it
                    displayDirty = true
                },
            )

            addLine(
                tips = listOf(
                    "§7The variables below are calculated with",
                    "${organicMatterItem.repoItemName} §7and ${fuelItem.repoItemName}.",
                ),
            ) {
                addString("§7Using ")
                addItemStack(organicMatterItem)
                addString(" §7and ")
                addItemStack(fuelItem)
            }

            addString(
                text = " §7Time per Compost: §b$format$formatPreview",
                tips = listOf(
                    "§7It takes §b$format §7for",
                    "§7your composter to create one §aCompost.",
                ),
            )
            addString(
                " §7$compostPerTitle: §e${multiplier.roundTo(2).addSeparators()}$compostPerTitlePreview",
                tips = listOf(
                    "§7The §aCompost Factor §7is calculated by adding",
                    "§aMulti Drop §7and §aComposter Speed §7together.",
                ),
            )
            addString(
                " §7Cost per $timeText: §6${totalCost.shortFormat()}$materialCostFormatPreview",
                tips = listOf(
                    "§7Shows how much you §cpay as cost §7in",
                    "§eOrganic Matter §7and §2Fuel§7.",
                ),
            )
            addString(
                " §7Profit per $timeText: §6${profit.shortFormat()}$profitFormatPreview",
                tips = listOf(
                    "§7Shows how much you make as §6profit §7from",
                    "§7selling §aCompost §7after subtracting the §ccosts§6.",
                ),
            )
            addVerticalSpacer()
        }
    }

    private fun MutableList<Renderable>.fillList(
        factors: Map<NeuInternalName, Double>,
        missing: Double,
        testOffsetRec: Int = 0,
        onClick: (NeuInternalName) -> Unit,
    ): NeuInternalName {
        val map = mutableMapOf<NeuInternalName, Double>()
        for ([internalName, factor] in factors) {
            map[internalName] = factor / getPrice(internalName)
        }

        val testOffset = if (testOffsetRec > map.size) {
            ChatUtils.userError("Invalid Composter Overlay Offset! $testOffset cannot be greater than ${map.size}!")
            testOffset = 0
            0
        } else testOffsetRec

        val first: NeuInternalName? = calculateFirst(map, testOffset, factors, missing, onClick)
        if (testOffset != 0) {
            add(
                Renderable.link("testOffset = $testOffset") {
                    ComposterOverlay.testOffset = 0
                    displayDirty = true
                },
            )
        }

        return first ?: error("First is empty!")
    }

    private fun MutableList<Renderable>.calculateFirst(
        map: MutableMap<NeuInternalName, Double>,
        testOffset: Int,
        factors: Map<NeuInternalName, Double>,
        missing: Double,
        onClick: (NeuInternalName) -> Unit,
    ): NeuInternalName? {
        var i = 0
        var first: NeuInternalName? = null
        for (internalName in map.sortedDesc().keys) {
            i++
            if (i < testOffset) continue
            if (first == null) first = internalName
            val factor = factors[internalName] ?: 1.0

            val item = internalName.getItemStack()
            val itemsNeeded = if (config.roundDown) {
                val amount = missing / factor
                if (amount > .75 && amount < 1.0) {
                    1.0
                } else {
                    floor(amount)
                }
            } else {
                ceil(missing / factor)
            }.toInt()

            addLine {
                if (testOffset != 0) addString("#$i ")
                addItemStack(item)
                add(formatPrice(internalName, itemsNeeded, onClick, factor))
            }

            if (i == 10 + testOffset) break
        }
        return first
    }

    private fun formatPrice(
        internalName: NeuInternalName,
        itemsNeeded: Int,
        onClick: (NeuInternalName) -> Unit,
        factor: Double,
    ): Renderable {
        val pricePer = getPrice(internalName)
        val selected = internalName == currentOrganicMatterItem || internalName == currentFuelItem

        val displayType = when (internalName) {
            in organicMatterFactors -> "§eOrganic Matter"
            in fuelFactors -> "§2Fuel"
            else -> error("no type found: $internalName")
        }
        val totalPrice = itemsNeeded * pricePer

        val tips = buildList {
            add(internalName.repoItemName)
            add(" ")
            add("§7Price per: ${pricePer.formatCoin()}")
            add("$displayType §7per: §e${factor.addSeparators()}")
            add("§7Need §8$itemsNeeded §7items for max $displayType")
            add("§7Total price: ${totalPrice.formatCoin()}")

            add("")
            if (selected) {
                add(internalName.createBuyTipLine("${KeyboardManager.getModifierKeyName()} + "))
            } else {
                add("§eClick to select for profit calculations!")
            }
        }

        val itemName = internalName.repoItemNameCompact
        val selectedFormat = if (selected) "§n" else ""
        val displayName = itemName.substring(0, 2) + selectedFormat + itemName.removeColor()

        return Renderable.clickable(
            text = "$displayName §8x${itemsNeeded.addSeparators()} ${totalPrice.formatCoinWithBrackets()}",
            onLeftClick = {
                onClick(internalName)
                if (KeyboardManager.isModifierKeyDown() && lastAttemptTime.passedSince() > 500.milliseconds) {
                    lastAttemptTime = SimpleTimeMark.now()
                    retrieveMaterials(internalName, internalName.repoItemName.removeColor(), itemsNeeded)
                }
            },
            tips = tips,
        )
    }

    private fun retrieveMaterials(internalName: NeuInternalName, itemName: String, itemsNeeded: Int) {
        if (itemsNeeded == 0) return
        if (config.retrieveFrom == BAZAAR &&
            !SkyBlockUtils.noTradeMode && internalName != BIOFUEL
        ) {
            return BazaarApi.searchForBazaarItem(internalName, itemsNeeded)
        }

        val havingInInventory = internalName.getAmountInInventory()
        if (havingInInventory >= itemsNeeded) {
            ChatUtils.chat("$itemName §8x$itemsNeeded §ealready found in inventory!")
            return
        }

        val havingInSacks: Int
        if (internalName.isMissingSackItem()) {
            // sunflower oil doesn't go into sacks so have to do this
            havingInSacks = 0
        } else {
            havingInSacks = internalName.getAmountInSacksOrNull() ?: run {
                GetFromSackApi.getFromSack(internalName, itemsNeeded - havingInInventory)
                // TODO Add sack type repo data

                val isDwarvenMineable = internalName.let { it == VOLTA || it == OIL_BARREL || it == BIOFUEL }
                val sackType = if (isDwarvenMineable) "Mining §eor §9Dwarven" else "Enchanted Agronomy"
                ChatUtils.clickableChat(
                    "Sacks could not be loaded. Click here and open your §9$sackType Sack §eto update the data!",
                    onClick = { HypixelCommands.sacks() },
                    "§eClick to run /sax!",
                    replaceSameMessage = true,
                )
                return
            }
        }
        if (havingInSacks == 0) {
            SoundUtils.playErrorSound(isWarning = false)
            if (SkyBlockUtils.noTradeMode) {
                ChatUtils.chat("No $itemName §efound in sacks. Opening recipe.")
                HypixelCommands.recipe(itemName)
            } else {
                ChatUtils.chat("No $itemName §efound in sacks. Opening Bazaar.")
                BazaarApi.searchForBazaarItem(internalName, itemsNeeded)
            }
            return
        }

        GetFromSackApi.getFromSack(internalName, itemsNeeded - havingInInventory)
        val havingInTotal = havingInInventory + havingInSacks
        if (itemsNeeded >= havingInTotal) {
            if (SkyBlockUtils.noTradeMode) {
                ChatUtils.chat("You're out of $itemName §ein your sacks!")
            } else {
                ChatUtils.clickableChat(
                    // TODO Add this as a separate feature, and then don't send any msg if the feature is disabled
                    "You're out of $itemName §ein your sacks! Click here to buy more on the Bazaar!",
                    onClick = { HypixelCommands.bazaar(itemName.removeColor()) },
                    "§eClick find on the bazaar!",
                )
            }
        }
    }

    private fun getPrice(internalName: NeuInternalName): Double {
        val price = internalName.getPrice(config.priceSource)
        if (internalName == BIOFUEL && price > 20_000) return 20_000.0

        return price
    }

    @HandleEvent
    private fun onNeuRepoReload() {
        updateOrganicMatterFactors()
    }

    // hopefully fix the display not working properly
    @HandleEvent
    private fun onIslandJoin(event: IslandJoinEvent) {
        if (event.island != GARDEN) return
        updateOrganicMatterFactors()
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<GardenJson>("Garden")
        organicMatter = data.organicMatter
        fuelFactors = data.fuel
        updateOrganicMatterFactors()
    }

    @HandleEvent
    private fun onConfigLoad() {
        with(config) {
            ConditionalUtils.onToggle(minimumOrganicMatter) {
                updateOrganicMatterFactors()
            }
        }
    }

    private fun updateOrganicMatterFactors() {
        try {
            organicMatterFactors = updateOrganicMatterFactors(organicMatter)
            displayDirty = true
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(
                e, "Failed to calculate composter overlay data",
                "organicMatter" to organicMatter,
            )
        }
    }

    // todo repo
    private val blockedItems = listOf(
        "POTION_AFFINITY_TALISMAN",
        "CROPIE_TALISMAN",
        "SPEED_TALISMAN",
        "SIMPLE_CARROT_CANDY",
        "JUICY_NOZZLE",
        "SALTY_NOZZLE",
    ).map { it.toInternalName() }

    private val HUGE_MUSHROOM_1 = "ENCHANTED_HUGE_MUSHROOM_1".toInternalName()
    private val HUGE_MUSHROOM_2 = "ENCHANTED_HUGE_MUSHROOM_2".toInternalName()

    private fun updateOrganicMatterFactors(baseValues: Map<NeuInternalName, Double>): Map<NeuInternalName, Double> {
        val map = mutableMapOf<NeuInternalName, Double>()
        for (internalName in NeuItems.allNeuRepoInternalNames()) {
            if (blockedItems.contains(internalName) || internalName.isArmor()) continue

            var [newId, amount] = NeuItems.getPrimitiveMultiplier(internalName)
            if (internalName == HUGE_MUSHROOM_1 || internalName == HUGE_MUSHROOM_2) {
                //  160 * 8 * 4 is 5120 and not 5184, but hypixel made an error, so we have to copy the error
                amount = 5184
            }
            baseValues[newId]?.let {
                val totalOrganicMatter = it * amount
                if (totalOrganicMatter <= config.minimumOrganicMatter.get()) continue
                map[internalName] = totalOrganicMatter
            }
        }
        return map
    }

    @HandleEvent
    private fun onChestGuiRender() {
        if (!isEnabled() || !inInventory) return
        if (EstimatedItemValue.isCurrentlyShowing()) return
        if (displayDirty) {
            update()
            displayDirty = false
        }

        organicMatterDisplay?.let {
            config.overlayOrganicMatterPos.renderRenderable(it, posLabel = "Composter Overlay Organic Matter")
        }
        fuelExtraDisplay?.let {
            config.overlayFuelExtrasPos.renderRenderable(it, posLabel = "Composter Overlay Fuel Extras")
        }
    }

    enum class TimeType(val display: String, val multiplier: Int) {
        COMPOST("Compost", 1),
        HOUR("Hour", 60 * 60),
        DAY("Day", 60 * 60 * 24),
        ;

        override fun toString(): String = display
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "garden.composterOverlay", "garden.composters.overlay")
        event.move(3, "garden.composterOverlayPriceType", "garden.composters.overlayPriceType")
        event.move(3, "garden.composterOverlayRetrieveFrom", "garden.composters.retrieveFrom")
        event.move(3, "garden.composterOverlayOrganicMatterPos", "garden.composters.overlayOrganicMatterPos")
        event.move(3, "garden.composterOverlayFuelExtrasPos", "garden.composters.overlayFuelExtrasPos")
        event.move(3, "garden.composterRoundDown", "garden.composters.roundDown")
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Garden Composter")

        event.addIrrelevant {
            add("currentOrganicMatterItem: $currentOrganicMatterItem")
            add("currentFuelItem: $currentFuelItem")

            add(" ")
            val composterUpgrades = ComposterApi.composterUpgrades
            if (composterUpgrades == null) {
                add("composterUpgrades is null")
            } else {
                for ([a, b] in composterUpgrades) {
                    add("upgrade $a: $b")
                }
            }

            add(" ")
            val tabListData = ComposterApi.tabListData
            for ([a, b] in tabListData) {
                add("tabListData $a: ${b.string}")
            }
        }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shtestcomposter") {
            description = "Test the composter overlay"
            category = DEVELOPER_DEBUG
            argCallback("offset", BrigadierArguments.integer()) {
                testOffset = it
                ChatUtils.chat("Composter test offset set to $testOffset.")
            }
        }
    }

    fun isEnabled(): Boolean = config.overlay
}
