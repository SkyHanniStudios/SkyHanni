package at.hannibal2.skyhanni.features.garden

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.garden.cropmilestones.CropMilestonesApi.getCurrentMilestoneTier
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.model.SkyblockStat.FARMING_FORTUNE
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.SkyHanniTickEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.features.garden.CropType.Companion.getTurboCrop
import at.hannibal2.skyhanni.features.garden.pests.PestApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.EnumUtils.enumJoinToPattern
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getFarmingForDummiesCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHypixelEnchantments
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.getTablistEndTime
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.nextAfter
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.InventoryGuiScaleCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.math.floor
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object FarmingFortuneDisplay {
    private val config get() = GardenApi.config.farmingFortunes

    private val patternGroup = RepoPattern.group("garden.fortunedisplay")

    /**
     * WRAPPED-REGEX-TEST: " Farming Fortune: 1234"
     */
    private val universalTabFortunePattern by patternGroup.pattern(
        "tablist.universal-no-color",
        " Farming Fortune: ${FARMING_FORTUNE.hypixelIcon}(?<fortune>\\d+)",
    )

    @Suppress("MaxLineLength")
    private val cropSpecificTabFortunePattern by patternGroup.pattern(
        "tablist.cropspecific-no-color",
        " (?<crop>${enumJoinToPattern<CropType> { it.cropName }}) Fortune: ${FARMING_FORTUNE.hypixelIcon}(?<fortune>\\d+)",
    )

    /**
     * REGEX-TEST: §7You have §6+12 Wheat Fortune
     */
    private val collectionPattern by patternGroup.pattern(
        "collection",
        "§7You have §6\\+(?<ff>\\d{1,3})${FARMING_FORTUNE.hypixelIcon} .*",
    )

    @Suppress("MaxLineLength")
    private val tooltipFortunePattern by patternGroup.pattern(
        "tooltip.new",
        "^§7Farming Fortune: §6\\+(?<display>[\\d.]+)(?: §2\\(\\+\\d\\))?(?: §9\\(\\+(?<reforge>\\d+)\\))?(?: §d\\(\\+(?<gemstone>\\d+)\\))?\$",
    )
    private val armorAbilityPattern by patternGroup.pattern(
        "armorability",
        "Tiered Bonus: .* [(](?<pieces>.*)/4[)]",
    )

    /**
     * REGEX-TEST: §7Piece Bonus: §6+10
     */
    private val lotusAbilityPattern by patternGroup.pattern(
        "lotusability",
        "§7Piece Bonus: §6+(?<bonus>.*)${FARMING_FORTUNE.hypixelIcon}",
    )

    /**
     * REGEX-TEST: §7Fermento Armor. §7Grants §60 Farming
     */
    // todo make pattern work on Melon and Cropie armor
    private val armorAbilityFortunePattern by patternGroup.pattern(
        "armorabilityfortune",
        "§7.*§7Grants §6(?<bonus>.*)${FARMING_FORTUNE.hypixelIcon}.*",
    )

    /**
     * WRAPPED-REGEX-TEST: " Bonus: INACTIVE"
     * WRAPPED-REGEX-TEST: " Bonus: +200 29m"
     * WRAPPED-REGEX-TEST: " Bonus: +200 5m 2s"
     * WRAPPED-REGEX-TEST: " Bonus: +200 8s"
     */
    private val pestFortuneBuffPattern by patternGroup.pattern(
        "pestfortunebuff-no-color",
        " Bonus: (?<inactive>INACTIVE)?(?:\\+(?<fortune>\\d+)${FARMING_FORTUNE.hypixelIcon} (?<time>.*))?.*",
    )

    private var display = emptyList<Renderable>()

    private var lastToolSwitch = SimpleTimeMark.farPast()

    private val latestFF: MutableMap<CropType, Double>? get() = GardenApi.storage?.latestTrueFarmingFortune

    private var currentCrop: CropType? = null

    private var tabFortuneUniversal: Double = 0.0
    private var tabFortuneCrop: Double = 0.0

    var displayedFortune = 0.0
    var reforgeFortune = 0.0
    var gemstoneFortune = 0.0
    var itemBaseFortune = 0.0
    var greenThumbFortune = 0.0
    var pesterminatorFortune = 0.0

    private var foundTabUniversalFortune = false
    private var foundTabCropFortune = false
    private var gardenJoinTime = SimpleTimeMark.farPast()
    private var firstBrokenCropTime = SimpleTimeMark.farPast()
    private var lastUniversalFortuneMissingError = SimpleTimeMark.farPast()
    private var lastCropFortuneMissingError = SimpleTimeMark.farPast()
    private var pestBonusExpireTime = SimpleTimeMark.farPast()
    private var hasWarnedPestBonus = true
    private var pestBonusFortune = 0

    private val ZORROS_CAPE = "ZORROS_CAPE".toInternalName()

    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onWidgetUpdate(event: WidgetUpdateEvent) {
        val widget = event.widget
        if (event.isWidget(TabWidget.STATS)) {
            checkStats(widget)
        } else if (event.isWidget(TabWidget.PESTS)) {
            checkPests(widget)
        }
    }

    private fun checkPests(widget: TabWidget) {
        pestFortuneBuffPattern.firstMatcher(widget.lines.map { it.string }) {
            val inactive = groupOrNull("inactive")
            val time = groupOrNull("time")?.let { getTablistEndTime(it, pestBonusExpireTime) }
            val fortune = groupOrNull("fortune")?.toIntOrNull()

            if (inactive != null) {
                pestBonusExpireTime = SimpleTimeMark.farPast()
                pestBonusFortune = 0
                if (!hasWarnedPestBonus) {
                    pestBuffExpireWarning()
                }
            } else if (time != null && fortune != null) {
                hasWarnedPestBonus = false
                pestBonusFortune = fortune
                pestBonusExpireTime = time

            }
            update()
        }
    }

    private fun checkStats(widget: TabWidget) {
        universalTabFortunePattern.firstMatcher(widget.lines.map { it.string }) {
            val fortune = group("fortune").toDouble()
            foundTabUniversalFortune = true
            if (fortune != tabFortuneUniversal) {
                tabFortuneUniversal = fortune
                update()
            }
        }
        cropSpecificTabFortunePattern.firstMatcher(widget.lines.map { it.string }) {
            val crop = CropType.getByName(group("crop"))
            val cropFortune = group("fortune").toDouble()

            currentCrop = crop
            foundTabCropFortune = true
            if (cropFortune != tabFortuneCrop) {
                tabFortuneCrop = cropFortune
                update()
            }
            if (GardenApi.cropInHand == crop) {
                latestFF?.put(crop, getCurrentFarmingFortune())
            }
        }
    }

    @HandleEvent
    private fun onGardenToolChange() {
        lastToolSwitch = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onGuiRenderTop() {
        if (InventoryUtils.inAnyInventory()) {
            InventoryGuiScaleCompat.withOriginalHudScale {
                renderDisplay()
            }
        } else {
            renderDisplay()
        }
    }

    private fun renderDisplay() {
        if (!isEnabled()) return
        if (GardenApi.hideExtraGuis()) return
        if (GardenApi.toolInHand == null) return
        config.position.renderRenderables(display, posLabel = "True Farming Fortune")
    }

    private fun pestBuffExpireWarning() {
        if (config.bonusFortuneChat) {
            ChatUtils.clickToActionOrDisable(
                "§cPest fortune buff has expired!",
                config::bonusFortuneChat,
                if (config.callPhillip) "call Phillip" else "teleport to the barn",
                action = {
                    if (config.callPhillip) {
                        HypixelCommands.call("Phillip")
                    } else {
                        HypixelCommands.teleportToPlot("barn")
                    }
                },
            )
        }
        if (config.bonusFortuneTitle) {
            TitleManager.sendTitle("§cPest Fortune Buff Has Expired!", duration = 3.seconds)
            playUserSound()
        }
        hasWarnedPestBonus = true
    }

    private fun update() {
        display = if (gardenJoinTime.passedSince() > 5.seconds && !foundTabUniversalFortune && !gardenJoinTime.isFarPast()) {
            drawMissingFortuneDisplay(false)
        } else if (firstBrokenCropTime.passedSince() > 10.seconds && !foundTabCropFortune && !firstBrokenCropTime.isFarPast()) {
            drawMissingFortuneDisplay(true)
        } else drawDisplay()
    }

    private fun drawDisplay() = buildList {
        val displayCrop = GardenApi.cropInHand ?: currentCrop ?: return@buildList

        var recentlySwitchedTool = lastToolSwitch.passedSince() < 1.5.seconds
        val wrongTabCrop = GardenApi.cropInHand != null && GardenApi.cropInHand != currentCrop
        val ffReduction = getPestFFReduction()

        val farmingFortune = if (wrongTabCrop) {
            (displayCrop.getLatestTrueFarmingFortune() ?: -1.0).also {
                recentlySwitchedTool = false
            }
        } else getCurrentFarmingFortune()

        val farmingFortuneText = if (config.compactFormat) "§6FF§7: " else "§6Farming Fortune§7: "
        val fortuneColorCode = if (ffReduction > 0) "§c" else "§e"
        val fortuneAmount = if (!recentlySwitchedTool && farmingFortune != -1.0) {
            farmingFortune.roundTo(0).addSeparators()
        } else "§7" + (displayCrop.getLatestTrueFarmingFortune()?.addSeparators() ?: "?")

        val latest = if (farmingFortune != -1.0) " latest" else ""
        val wrongTabCropText = "§cBreak §e${GardenApi.cropInHand?.cropName}§c to see" + latest + " fortune!"

        add(
            Renderable.horizontal(
                Renderable.item(displayCrop.icon),
                if (!wrongTabCrop || !config.compactFormat) {
                    Renderable.text(farmingFortuneText + fortuneColorCode + fortuneAmount)
                } else {
                    Renderable.hoverTips("$farmingFortuneText§c???", listOf(wrongTabCropText))
                },
            ),
        )

        if (config.showPestBonusFortune) addString(pestBuffString())

        if (ffReduction > 0) {
            if (config.compactFormat) {
                addString("§cPests: §7-§e$ffReduction%")
            } else {
                addString("§cPests are reducing your fortune by §e$ffReduction%§c!")
            }
        }

        if (wrongTabCrop && !config.hideMissingFortuneWarnings && !config.compactFormat) {
            addString(wrongTabCropText)
        }
    }

    private fun pestBuffString(): String {
        val bonusInfo = if (pestBonusExpireTime.isInPast()) {
            "§cInactive!"
        } else {
            "§6+$pestBonusFortune☘ §b${pestBonusExpireTime.timeUntil().format()}"
        }
        return if (config.compactFormat) bonusInfo else "§eBonus: $bonusInfo"
    }

    private fun drawMissingFortuneDisplay(cropFortune: Boolean) = buildList {
        if (config.hideMissingFortuneWarnings) return@buildList
        if (cropFortune) {
            add(
                Renderable.clickable(
                    if (config.compactFormat) "§cMissing FF!" else "§cMissing Crop Fortune! Enable The Stats Widget",
                    tips = listOf(
                        "§cEnable the Stats widget and enable",
                        "§cshowing latest Crop Fortune.",
                    ),
                    onLeftClick = {
                        HypixelCommands.widget()
                    },
                ),
            )
        } else {
            add(
                Renderable.clickable(
                    if (config.compactFormat) "§cMissing FF!" else "§cNo Farming Fortune Found! Enable The Stats Widget",
                    tips = listOf(
                        "§cEnable the Stats widget and enable",
                        "§cshowing the Farming Fortune stat.",
                    ),
                    onLeftClick = {
                        HypixelCommands.widget()
                    },
                ),
            )
        }
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnIsland = GARDEN)
    private fun onTick(event: SkyHanniTickEvent) {
        if (event.isMod(2)) update()
        if (gardenJoinTime.passedSince() > 5.seconds && !foundTabUniversalFortune && !gardenJoinTime.isFarPast()) {
            if (lastUniversalFortuneMissingError.passedSince() < 20.seconds) return
            ChatUtils.clickableChat(
                "§cCan not read Farming Fortune from tab list! Open /widget, enable the Stats Widget and show the Farming Fortune " +
                    "stat, also give the widget enough priority.",
                onClick = { HypixelCommands.widget() },
                "§eClick to run /widget!",
                replaceSameMessage = true,
            )
            lastUniversalFortuneMissingError = SimpleTimeMark.now()
        }
        if (firstBrokenCropTime.passedSince() > 10.seconds && !foundTabCropFortune && !firstBrokenCropTime.isFarPast()) {
            if (lastCropFortuneMissingError.passedSince() < 20.seconds || !GardenApi.isCurrentlyFarming()) return
            ChatUtils.clickableChat(
                "§cCan not read Crop Fortune from tab list! Open /widget, enable the Stats Widget and show latest Crop Fortune, " +
                    "also give the widget enough priority.",
                onClick = { HypixelCommands.widget() },
                "§eClick to run /widget!",
                replaceSameMessage = true,
            )
            lastCropFortuneMissingError = SimpleTimeMark.now()
        }
    }

    @HandleEvent
    private fun onCropClick() {
        if (firstBrokenCropTime == SimpleTimeMark.farPast()) firstBrokenCropTime = SimpleTimeMark.now()
    }

    @HandleEvent
    private fun onWorldChange() {
        display = emptyList()
        gardenJoinTime = SimpleTimeMark.now()
        firstBrokenCropTime = SimpleTimeMark.farPast()
        foundTabUniversalFortune = false
        foundTabCropFortune = false
    }

    private fun isEnabled(): Boolean = GardenApi.inGarden() && config.display

    private fun getPestFFReduction(): Int {
        val bpc = SkyblockStat.BONUS_PEST_CHANCE.lastKnownValue ?: 0.0
        val pests = (PestApi.scoreboardPests - floor(bpc / 100).toInt()).coerceAtLeast(0)

        return when (pests) {
            in 0..3 -> 0
            4 -> 5
            5 -> 15
            6 -> 30
            7 -> 50
            else -> 75
        }
    }

    fun getToolFortune(internalName: NeuInternalName?): Double {
        if (internalName == null) return 0.0
        val string = internalName.asString()
        if (string == "THEORETICAL_HOE") {
            return 0.0
        }
        return if (string.startsWith("THEORETICAL_HOE")) {
            val digit = string.last().digitToIntOrNull() ?: ErrorManager.skyHanniError(
                "Failed to read the tool fortune.",
                "internalName" to internalName,
                "string" to string,
                "string.last()" to string.last(),
            )
            listOf(10.0, 25.0, 50.0)[digit - 1]
        } else when (string) {
            "FUNGI_CUTTER" -> 30.0
            "COCO_CHOPPER" -> 20.0
            else -> 0.0
        }
    }

    fun getTurboCropFortune(tool: SafeItemStack?, cropType: CropType?): Double {
        val crop = cropType ?: return 0.0
        return tool?.getHypixelEnchantments()?.get(crop.getTurboCrop())?.let { it * 5.0 } ?: 0.0
    }

    fun getCollectionFortune(tool: SafeItemStack?): Double {
        val string = tool?.getLore()?.nextAfter("§6Collection Analysis", 3) ?: return 0.0
        return collectionPattern.matchMatcher(string) { group("ff").toDoubleOrNull() } ?: 0.0
    }

    fun getDedicationFortune(tool: SafeItemStack?, cropType: CropType?): Double {
        if (cropType == null) return 0.0
        val dedicationLevel = tool?.getHypixelEnchantments()?.get("dedication") ?: 0
        val dedicationMultiplier = listOf(0.0, 0.5, 0.75, 1.0, 2.0)[dedicationLevel]
        val cropMilestone = cropType.getCurrentMilestoneTier()?.toDouble() ?: 0.0
        return dedicationMultiplier * cropMilestone
    }

    fun getSunderFortune(tool: SafeItemStack?) = (tool?.getHypixelEnchantments()?.get("sunder") ?: 0) * 12.5
    fun getHarvestingFortune(tool: SafeItemStack?) = (tool?.getHypixelEnchantments()?.get("harvesting") ?: 0) * 12.5
    fun getCultivatingFortune(tool: SafeItemStack?) = (tool?.getHypixelEnchantments()?.get("cultivating") ?: 0) * 2.0
    fun getPesterminatorFortune(tool: SafeItemStack?) = (tool?.getHypixelEnchantments()?.get("pesterminator") ?: 0) * 2.0

    fun getAbilityFortune(internalName: NeuInternalName, lore: List<String>): Double {
        var pieces = 0

        for (line in lore) {
            if (internalName.startsWith("LOTUS_")) {
                lotusAbilityPattern.matchMatcher(line) {
                    return group("bonus").toDouble()
                }
            }
            armorAbilityPattern.matchMatcher(line.removeColor()) {
                pieces = group("pieces").toInt()
            }

            armorAbilityFortunePattern.matchMatcher(line) {
                return if (pieces < 2) 0.0 else group("bonus").toDouble() / pieces
            }
        }

        return 0.0
    }

    fun loadFortuneLineData(tool: SafeItemStack?, enchantmentFortune: Double) {
        displayedFortune = 0.0
        reforgeFortune = 0.0
        gemstoneFortune = 0.0
        itemBaseFortune = 0.0
        greenThumbFortune = 0.0
        pesterminatorFortune = getPesterminatorFortune(tool)

        // TODO code cleanup (after ff rework)

        val lore = tool?.getLore() ?: return
        for (line in lore) {
            tooltipFortunePattern.matchMatcher(line) {
                displayedFortune = group("display")?.toDouble() ?: 0.0
                reforgeFortune = groupOrNull("reforge")?.toDouble() ?: 0.0
                gemstoneFortune = groupOrNull("gemstone")?.toDouble() ?: 0.0
            } ?: continue

            itemBaseFortune = if (tool.getInternalName().contains("LOTUS")) {
                5.0
            } else if (tool.getInternalName() == ZORROS_CAPE) {
                10.0
            } else {
                val dummiesFF = (tool.getFarmingForDummiesCount() ?: 0) * 1.0
                displayedFortune - reforgeFortune - gemstoneFortune - pesterminatorFortune - enchantmentFortune - dummiesFF
            }

            greenThumbFortune = if (tool.getInternalName().let { it.contains("LOTUS") || it == ZORROS_CAPE }) {
                displayedFortune - reforgeFortune - itemBaseFortune
            } else 0.0
        }
    }

    @JvmStatic
    fun playUserSound() {
        with(config.sound) {
            SoundUtils.createSound(name, pitch, isWarning = true).playSound()
        }
    }

    fun getCurrentFarmingFortune() = tabFortuneUniversal + tabFortuneCrop

    fun CropType.getLatestTrueFarmingFortune() = latestFF?.get(this)

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "garden.farmingFortuneDisplay", "garden.farmingFortunes.display")
        event.move(3, "garden.farmingFortuneDropMultiplier", "garden.farmingFortunes.dropMultiplier")
        event.move(3, "garden.farmingFortunePos", "garden.farmingFortunes.pos")

        event.move(87, "garden.farmingFortunes.pos", "garden.farmingFortunes.position")
    }
}
