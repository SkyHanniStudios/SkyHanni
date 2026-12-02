package at.hannibal2.skyhanni.features.garden

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.EliteDevApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.pet.CurrentPetApi
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.data.HypixelData
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenJson
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.IslandJoinEvent
import at.hannibal2.skyhanni.events.ProfileDataReadyEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.garden.GardenToolChangeEvent
import at.hannibal2.skyhanni.events.garden.farming.CropClickEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.features.event.hoppity.HoppityCollectionStats
import at.hannibal2.skyhanni.features.garden.CropType.Companion.getCropType
import at.hannibal2.skyhanni.features.garden.CropType.Companion.isTimeFlower
import at.hannibal2.skyhanni.features.garden.composter.ComposterOverlay
import at.hannibal2.skyhanni.features.garden.contest.FarmingContestApi
import at.hannibal2.skyhanni.features.garden.farming.GardenBestCropTime
import at.hannibal2.skyhanni.features.garden.farming.GardenCropSpeed
import at.hannibal2.skyhanni.features.garden.inventory.SkyMartCopperPrice
import at.hannibal2.skyhanni.features.garden.pests.PestApi.patternGroup
import at.hannibal2.skyhanni.features.garden.pests.PesthunterProfit
import at.hannibal2.skyhanni.features.garden.plot.GardenPlotApi
import at.hannibal2.skyhanni.features.garden.plot.GardenPlotApi.checkCurrentPlot
import at.hannibal2.skyhanni.features.garden.visitor.VisitorApi
import at.hannibal2.skyhanni.features.inventory.CurrentEquipmentApi
import at.hannibal2.skyhanni.features.inventory.EquipmentSlot
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFShopPrice
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.isBabyCrop
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.LocationUtils.isPlayerInside
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getCultivatingCounter
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHoeExp
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHypixelEnchantments
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getOldHoeCounter
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.addSkyHanniUtm
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.containsKeys
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.world.phys.AABB
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object GardenApi {

    private const val GARDEN_OVERFLOW_EXP = 10000

    private val RARE_MOOSHROOM_COW_PET = "MOOSHROOM_COW;2".toInternalName()
    val SQUEAKY_MOUSEMAT = "SQUEAKY_MOUSEMAT".toInternalName()
    val SUNS_GRASP = "SUNS_GRASP".toInternalName()

    var toolInHand: String? = null
    var itemInHand: SafeItemStack? = null
    var cropInHand: CropType? = null
    var lastBrokenCropType: CropType? = null
    var pestCooldownEndTime = SimpleTimeMark.farPast()
    var lastCropBrokenTime = SimpleTimeMark.farPast()
    val mushroomCowPet
        get() = CurrentPetApi.isCurrentPetOrHigherRarity(RARE_MOOSHROOM_COW_PET)
    private var inBarn = false
    val onBarnPlot get() = inBarn && inGarden()
    val onUnfarmablePlot get() = inGarden() && (inBarn || GardenPlotApi.inGreenhouse())
    val storage get() = ProfileStorageData.profileSpecific?.garden
    val config get() = SkyHanniMod.feature.garden
    var totalAmountVisitorsExisting = 0
    var gardenExp: Long?
        get() = storage?.experience
        set(value) {
            value?.let {
                storage?.experience = it
            }
        }
    private val cropIconCache = TimeLimitedCache<String, SafeItemStack>(10.minutes)
    val barnArea = AABB(35.5, 70.0, -4.5, -32.5, 100.0, -46.5)
    private var gardenExpTiers = emptyList<Int>()
    private var extraFarmingTools = emptySet<NeuInternalName>()

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    fun onItemInHandChange() {
        checkItemInHand()
    }

    @HandleEvent(InventoryCloseEvent::class)
    fun onInventoryClose() {
        if (!inGarden()) return
        checkItemInHand()
        DelayedRun.runDelayed(500.milliseconds) {
            if (inGarden()) {
                checkItemInHand()
            }
        }
    }

    @HandleEvent
    fun onTick(event: SkyHanniTickEvent) {
        if (!inGarden()) return
        if (event.isMod(10, 1)) {
            inBarn = barnArea.isPlayerInside()
            if (cropInHand.isTimeFlower()) checkItemInHand()

            // We ignore random hypixel moments
            MinecraftCompat.screen ?: return
            checkItemInHand()
        }
    }

    @HandleEvent
    fun onIslandJoin(event: IslandJoinEvent) {
        if (event.island != IslandType.GARDEN) return
        checkItemInHand()
        checkCurrentPlot()
    }

    @HandleEvent
    fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Garden API")
        if (!inGarden()) return event.addIrrelevant("Not in garden")

        event.addData {
            if (cropIconCache.isNotEmpty()) {
                add("cropIconCache:")
                addAll(
                    cropIconCache.map { (key, value) ->
                        " $key: ${value.getInternalName()}"
                    },
                )
            } else {
                add("cropIconCache is empty")
            }
        }
    }

    private fun updateGardenTool() {
        GardenToolChangeEvent(cropInHand, itemInHand, toolInHand).post()
    }

    private fun checkItemInHand() {
        val toolItem = InventoryUtils.getItemInHand()
        val crop = toolItem?.getCropType()
        val newTool = getToolInHand(toolItem, crop)
        if (itemInHand?.getItemUuid() != toolItem?.getItemUuid() || crop != cropInHand && !(toolInHand == null && newTool == null)) {
            toolInHand = newTool
            cropInHand = crop
            itemInHand = toolItem
            updateGardenTool()
        }
    }

    private fun getToolInHand(toolItem: SafeItemStack?, crop: CropType?): String? {
        if (crop != null) return crop.cropName

        val internalName = toolItem?.getInternalName() ?: return null
        return if (isOtherTool(internalName)) internalName.asString() else null
    }

    private fun isOtherTool(internalName: NeuInternalName): Boolean =
        internalName in extraFarmingTools

    fun NeuInternalName.isFarmingTool() = getCropType() != null || isOtherTool(this)

    fun inGarden() = IslandType.GARDEN.isInIsland()

    fun isCurrentlyFarming() =
        inGarden() && GardenCropSpeed.averageBlocksPerSecond > 0.0 && (hasFarmingToolInHand() || hasActiveSunsGrasp())

    fun hasFarmingToolInHand() = InventoryUtils.getItemInHand()?.let {
        val crop = it.getCropType()
        getToolInHand(it, crop) != null
    } ?: false

    fun isHoldingCropFever(): Boolean =
        InventoryUtils.getItemInHand()?.getHypixelEnchantments()?.containsKeys("ultimate_crop_fever") == true

    fun hasMousematInHand(): Boolean = InventoryUtils.getItemInHand()?.getInternalName() == SQUEAKY_MOUSEMAT

    fun hasActiveSunsGrasp(): Boolean =
        CurrentEquipmentApi.getEquipment(EquipmentSlot.GLOVES)?.getInternalName() == SUNS_GRASP &&
            InventoryUtils.getItemInHand() == null

    fun NeuInternalName.getCropType(): CropType? =
        if (this.startsWith("THEORETICAL_HOE_SUNFLOWER")) CropType.getTimeFlower()
        else CropType.entries.firstOrNull { this.startsWith(it.toolName) }

    fun SafeItemStack.getCropType() = getInternalName().getCropType()

    fun readCounter(itemStack: SafeItemStack): Long? =
        itemStack.getCultivatingCounter() ?: itemStack.getHoeExp() ?: itemStack.getOldHoeCounter()

    fun CropType.getItemStackCopy(iconId: String): SafeItemStack = cropIconCache.getOrPut(iconId) { icon.copy() }

    fun hideExtraGuis() = ComposterOverlay.inInventory ||
        AnitaMedalProfit.inInventory ||
        SkyMartCopperPrice.inInventory ||
        FarmingContestApi.inInventory ||
        VisitorApi.inInventory ||
        CFShopPrice.inInventory ||
        CFApi.inChocolateFactory ||
        CFApi.chocolateFactoryPaused ||
        HoppityCollectionStats.inInventory ||
        PesthunterProfit.isInInventory()

    @HandleEvent(ProfileDataReadyEvent::class)
    fun onProfileDataReady() {
        GardenBestCropTime.reset()
    }

    fun getCurrentlyFarmedCrop(): CropType? {
        if (toolInHand == null) return null
        val brokenCrop = GardenCropSpeed.lastBrokenCrop
        return lastBrokenCropType ?: cropInHand ?: brokenCrop
    }

    private var lastLocation: LorenzVec? = null

    @RegexTest("Farming Toolkit")
    private val toolkitInventoryPattern by patternGroup.pattern(
        "toolkit.inventory",
        "Farming Toolkit"
    )
    val toolkitInventory = InventoryDetector { toolkitInventoryPattern }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    fun onBlockClick(event: BlockClickEvent) {
        // TODO Reevaluate this if Hypixel ever adds right click harvest crops
        if (event.clickType != InteractClickType.LEFT_CLICK) return

        val cropBroken = event.getCropType() ?: return
        val blockState = event.blockState
        if (cropBroken.multiplier == 1 && blockState.isBabyCrop()) return

        val position = event.position
        if (lastLocation == position) {
            return
        }

        lastLocation = position
        CropClickEvent(event, cropBroken).post()
    }

    fun getExpForLevel(requestedLevel: Int): Long {
        var totalExp = 0L
        var tier = 0
        for (tierExp in gardenExpTiers) {
            totalExp += tierExp
            tier++
            if (tier == requestedLevel) {
                return totalExp
            }
        }

        while (tier < requestedLevel) {
            totalExp += GARDEN_OVERFLOW_EXP
            tier++
            if (tier == requestedLevel) {
                return totalExp
            }
        }
        return 0
    }

    fun getGardenLevel(overflow: Boolean = true): Int {
        val gardenExp = this.gardenExp ?: return 0
        var tier = 0
        var totalExp = 0L
        for (tierExp in gardenExpTiers) {
            totalExp += tierExp
            if (totalExp > gardenExp) {
                return tier
            }
            tier++
        }
        if (overflow) {
            totalExp += GARDEN_OVERFLOW_EXP

            while (totalExp < gardenExp) {
                tier++
                totalExp += GARDEN_OVERFLOW_EXP
            }
        }
        return tier
    }

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<GardenJson>("Garden")
        gardenExpTiers = data.gardenExp
        totalAmountVisitorsExisting = data.visitors.size
        extraFarmingTools = data.extraFarmingTools
    }

    @HandleEvent
    fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shresetcropspeed") {
            description = "Resets garden crop speed data and best crop time data"
            category = CommandCategory.USERS_RESET
            callback {
                storage?.cropsPerSecond?.clear()
                GardenBestCropTime.reset()
                updateGardenTool()
                ChatUtils.chat("Manually reset all crop speed data!")
            }
        }
        event.registerBrigadier("ff") {
            description = "Opens the Farming Fortune Guide"
            category = CommandCategory.USERS_ACTIVE
            simpleCallback {
                if (!SkyBlockUtils.inSkyBlock) {
                    ChatUtils.userError("Join SkyBlock to open the fortune guide!")
                } else {
                    val name = PlayerUtils.getName()
                    var profile = HypixelData.profileName
                    if (profile.isNotEmpty()) profile += "/"
                    ChatUtils.clickableLinkChat(
                        "§cSkyHannis /ff display is no longer being developed! " +
                            "§6Click §bhere §6to see your updated fortune progress and " +
                            "cheapest upgrades on ${EliteDevApi.ELITE_DOMAIN} instead!",
                        "${EliteDevApi.ELITE_URL}/@$name/${profile}fortune".addSkyHanniUtm() + "#fortune",
                    )
                }
            }

        }
    }
}
