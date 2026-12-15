package at.hannibal2.skyhanni.features.misc.items

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ReforgeApi
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemValueCalculationDataJson
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi.isBazaarItem
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValue.shouldIgnoreDraw
import at.hannibal2.skyhanni.features.nether.kuudra.KuudraApi.getArmorKuudraTier
import at.hannibal2.skyhanni.features.nether.kuudra.KuudraApi.isKuudraArmor
import at.hannibal2.skyhanni.features.nether.kuudra.KuudraApi.kuudraArmorTiers
import at.hannibal2.skyhanni.features.nether.kuudra.KuudraApi.removeKuudraTier
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.EssenceUtils
import at.hannibal2.skyhanni.utils.EssenceUtils.getEssencePrices
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemNameResolver
import at.hannibal2.skyhanni.utils.ItemPriceUtils.formatCoin
import at.hannibal2.skyhanni.utils.ItemPriceUtils.formatCoinWithBrackets
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getNpcPriceOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPriceName
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPriceOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getRawCraftCostOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemRarityOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.ItemUtils.getNumberedName
import at.hannibal2.skyhanni.utils.ItemUtils.getPetInternalNameWithLevel
import at.hannibal2.skyhanni.utils.ItemUtils.getReadableNBTDump
import at.hannibal2.skyhanni.utils.ItemUtils.isRune
import at.hannibal2.skyhanni.utils.ItemUtils.itemNameWithoutColor
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems.getItemStackOrNull
import at.hannibal2.skyhanni.utils.NumberUtil.intPow
import at.hannibal2.skyhanni.utils.PrimitiveIngredient
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getAbilityScrolls
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getAppliedPocketSackInASack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getArmorDye
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getBookwormBookCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getDrillUpgrades
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getDungeonStarCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getEnrichment
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getExtraAttributes
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getFarmingForDummiesCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getFreeWill
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getGemstones
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHelmetSkin
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHotPotatoCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getHypixelEnchantments
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemId
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getManaDisintegrators
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getMithrilInfusion
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getOverclockerCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getPetLevel
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getPolarvoidBookCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getPowerScroll
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getReforgeModifier
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getRodParts
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getRune
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getSilexCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getStarCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getTransmissionTunerCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getWetBookCount
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasArtOfPeace
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasArtOfWar
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasBookOfStats
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasDivanPowderCoating
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasEtherwarp
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasJalapenoBook
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.hasWoodSingularity
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.isRecombobulated
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.StringUtils.allLettersFirstUppercase
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sorted
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sortedDesc
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sumByKey
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.compat.NbtCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.getCompoundOrDefault
import at.hannibal2.skyhanni.utils.compat.getStringOrDefault
import io.github.notenoughupdates.moulconfig.observer.Property
import java.util.Locale
import kotlin.random.Random

// TODO split into smaller sub classes
@Suppress("LargeClass")
object EstimatedItemValueCalculator {

    private val config get() = SkyHanniMod.feature.inventory.estimatedItemValues

    var starChange = 0
        get() = if (SkyBlockUtils.debug) field else 0

    private val additionalCostFunctions = listOf(
        ::addReforgeStone,

        // once
        ::addRecombobulator,
        ::addArtOfWar,
        ::addArtOfPeace,
        ::addEtherwarp,
        ::addPowerScrolls,
        ::addWoodSingularity,
        ::addJalapenoBook,
        ::addStatsBook,
        ::addEnrichment,
        ::addDivanPowderCoating,
        ::addMithrilInfusion,
        ::addFreeWill,

        // counted
        ::addCrimsonPrestige,
        ::addStars, // crimson, dungeon
        ::addMasterStars,
        ::addHotPotatoBooks,
        ::addWetBook,
        ::addFarmingForDummies,
        ::addOverclocker,
        ::addSilex,
        ::addTransmissionTuners,
        ::addManaDisintegrators,
        ::addPolarvoidBook,
        ::addBookwormBook,
        ::addPocketSackInASack,

        // cosmetic
        ::addHelmetSkin,
        ::addArmorDye,
        ::addRune,

        // dynamic
        ::addAbilityScrolls,
        ::addBoosters,
        ::addDrillUpgrades,
        ::addRodUpgrades,
        ::addGemstoneSlotUnlockCost,
        ::addGemstones,
        ::addEnchantments,
    )

    private val FARMING_FOR_DUMMIES = "FARMING_FOR_DUMMIES".toInternalName()
    private val OVERCLOCKER_3000 = "OVERCLOCKER_3000".toInternalName()
    private val ETHERWARP_CONDUIT = "ETHERWARP_CONDUIT".toInternalName()
    private val ETHERWARP_MERGER = "ETHERWARP_MERGER".toInternalName()
    private val FUMING_POTATO_BOOK = "FUMING_POTATO_BOOK".toInternalName()
    private val HOT_POTATO_BOOK = "HOT_POTATO_BOOK".toInternalName()
    private val SILEX = "SIL_EX".toInternalName()
    private val TRANSMISSION_TUNER = "TRANSMISSION_TUNER".toInternalName()
    private val MANA_DISINTEGRATOR = "MANA_DISINTEGRATOR".toInternalName()
    private val RECOMBOBULATOR_3000 = "RECOMBOBULATOR_3000".toInternalName()
    private val JALAPENO_BOOK = "JALAPENO_BOOK".toInternalName()
    private val WOOD_SINGULARITY = "WOOD_SINGULARITY".toInternalName()
    private val DIVAN_POWDER_COATING = "DIVAN_POWDER_COATING".toInternalName()
    private val ART_OF_WAR = "THE_ART_OF_WAR".toInternalName()
    private val BOOK_OF_STATS = "BOOK_OF_STATS".toInternalName()
    private val ART_OF_PEACE = "THE_ART_OF_PEACE".toInternalName()
    private val WET_BOOK = "WET_BOOK".toInternalName()
    private val POLARVOID_BOOK = "POLARVOID_BOOK".toInternalName()
    private val POCKET_SACK_IN_A_SACK = "POCKET_SACK_IN_A_SACK".toInternalName()
    private val BOOKWORM_BOOK = "BOOKWORM_BOOK".toInternalName()
    private val STONK_PICKAXE = "STONK_PICKAXE".toInternalName()
    private val MITHRIL_INFUSION = "MITHRIL_INFUSION".toInternalName()
    private val FREE_WILL = "FREE_WILL".toInternalName()

    // TODO Extend this to actually take a price source instead of having price source be decided by Estimated Item Value config
    fun getTotalPrice(stack: SafeItemStack, ignoreBasePrice: Boolean = false): Double? {
        val (totalPrice, basePrice) = calculate(stack, mutableListOf())
        if (ignoreBasePrice && totalPrice == basePrice) {
            return null
        }
        return totalPrice
    }

    fun calculate(stack: SafeItemStack, list: MutableList<String>): Pair<Double, Double> {
        val basePrice = addBaseItem(stack, list)
        // The value of enchantments will already be added in ::addEnchantments, so set to 0 to avoid double counting
        val foldValue = if (stack.getItemId() == "ENCHANTED_BOOK") 0.0
        else basePrice
        val totalPrice = additionalCostFunctions.fold(foldValue) { total, function -> total + function(stack, list) }
        if (totalPrice != basePrice) addSentimentalValue(stack, list)
        return totalPrice to basePrice
    }

    // Not part of the total
    private fun addSentimentalValue(stack: SafeItemStack, list: MutableList<String>) {
        if (!TimeUtils.isAprilFoolsDay) return
        if (stack.shouldIgnoreDraw()) return
        val seed = (stack.getItemUuid() ?: stack.getInternalName().asString()).hashCode()
        val value = Random(seed).nextInt(50, 20_001)
        list.add("§7Sentimental Value: ${value.formatCoinWithBrackets()}")
    }

    private fun addReforgeStone(stack: SafeItemStack, list: MutableList<String>): Double {
        val rawReforgeName = stack.getReforgeModifier() ?: return 0.0

        val reforge = ReforgeApi.reforgeStones.firstOrNull {
            rawReforgeName == it.nbtModifier
        } ?: return 0.0
        val internalName = reforge.reforgeStone ?: return 0.0
        val reforgeStonePrice = internalName.getPrice()
        val reforgeStoneName = internalName.repoItemName
        val applyCost = reforge.costs.takeIfNotEmpty()?.let {
            getReforgeStoneApplyCost(stack, it, internalName)
        } ?: return 0.0

        list.add("§7Reforge: §9${reforge.name}")
        list.add(" §7Stone: $reforgeStoneName ${reforgeStonePrice.formatCoinWithBrackets()}")
        list.add(" §7Apply cost: ${applyCost.formatCoinWithBrackets()}")
        return reforgeStonePrice + applyCost
    }

    private fun getReforgeStoneApplyCost(
        stack: SafeItemStack,
        reforgeCosts: Map<LorenzRarity, Long>,
        reforgeStone: NeuInternalName,
    ): Int? {
        var itemRarity = stack.getItemRarityOrNull() ?: return null

        // Catch cases of special or very special
        if (itemRarity > LorenzRarity.MYTHIC) {
            itemRarity = LorenzRarity.LEGENDARY
        } else {
            if (stack.isRecombobulated()) {
                val oneBelow = itemRarity.oneBelow(logError = false)
                if (oneBelow == null) {
                    ErrorManager.logErrorStateWithData(
                        "Wrong item rarity detected in estimated item value for item ${stack.hoverName.formattedTextCompatLeadingWhiteLessResets()}",
                        "Recombobulated item is common",
                        "internal name" to stack.getInternalName(),
                        "itemRarity" to itemRarity,
                        "item name" to stack.hoverName.formattedTextCompatLeadingWhiteLessResets(),
                        "item nbt" to stack.readNbtDump(),
                    )
                    return null
                }
                itemRarity = oneBelow
            }
        }

        return reforgeCosts[itemRarity]?.toInt() ?: run {
            ErrorManager.logErrorStateWithData(
                "Could not calculate reforge cost for item ${stack.hoverName.formattedTextCompatLeadingWhiteLessResets()}",
                "Item not in NEU repo reforge cost",
                "reforgeCosts" to reforgeCosts,
                "itemRarity" to itemRarity,
                "internal name" to stack.getInternalName(),
                "item name" to stack.hoverName.formattedTextCompatLeadingWhiteLessResets(),
                "reforgeStone" to reforgeStone,
                "item nbt" to stack.readNbtDump(),
            )
            null
        }
    }

    private fun addRecombobulator(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.isRecombobulated()) return 0.0

        return list.formatHaving("Recombobulated", RECOMBOBULATOR_3000)
    }

    private fun addJalapenoBook(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasJalapenoBook()) return 0.0

        return list.formatHaving("Jalapeno Book", JALAPENO_BOOK)
    }

    private fun addWoodSingularity(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasWoodSingularity()) return 0.0

        return list.formatHaving("Wood Singularity", WOOD_SINGULARITY)
    }

    private fun addDivanPowderCoating(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasDivanPowderCoating()) return 0.0

        return list.formatHaving("Divan Powder Coating", DIVAN_POWDER_COATING)
    }

    private fun addMithrilInfusion(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.getMithrilInfusion()) return 0.0
        return list.formatHaving("Mithril Infusion", MITHRIL_INFUSION)
    }

    private fun addFreeWill(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.getFreeWill()) return 0.0
        return list.formatHaving("Free Will", FREE_WILL)
    }

    private fun addArtOfWar(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasArtOfWar()) return 0.0

        return list.formatHaving("The Art of War", ART_OF_WAR)
    }

    private fun addStatsBook(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasBookOfStats()) return 0.0

        return list.formatHaving("Book of Stats", BOOK_OF_STATS)
    }

    // TODO untested
    private fun addArtOfPeace(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasArtOfPeace()) return 0.0

        return list.formatHaving("The Art Of Peace", ART_OF_PEACE)
    }

    private fun addPowerScrolls(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getPowerScroll() ?: return 0.0

        val name = internalName.itemNameWithoutColor
        return list.formatHaving(name, internalName)
    }

    private fun MutableList<String>.formatHaving(label: String, internalName: NeuInternalName): Double {
        val price = internalName.getPrice()
        add("§7$label: §a§l✔ ${price.formatCoinWithBrackets()}")
        return price
    }

    private fun addEtherwarp(stack: SafeItemStack, list: MutableList<String>): Double {
        if (!stack.hasEtherwarp()) return 0.0
        val price = ETHERWARP_CONDUIT.getPrice() + ETHERWARP_MERGER.getPrice()
        list.add("§7Etherwarp: §a§l✔ ${price.formatCoinWithBrackets()}")
        return price
    }

    private fun addMasterStars(stack: SafeItemStack, list: MutableList<String>): Double {
        var totalStars = stack.getDungeonStarCount() ?: return 0.0
        starChange.takeIf { it != 0 }?.let {
            totalStars += it
        }

        val masterStars = (totalStars - 5).coerceAtMost(5)
        if (masterStars < 1) return 0.0

        var price = 0.0

        val stars = mapOf(
            "FIRST" to 1,
            "SECOND" to 2,
            "THIRD" to 3,
            "FOURTH" to 4,
            "FIFTH" to 5,
        )

        for ((prefix, number) in stars) {
            if (masterStars >= number) {
                price += "${prefix}_MASTER_STAR".toInternalName().getPrice()
            }
        }

        list.add(formatProgress("Master Stars", masterStars, max = 5, price))
        return price
    }

    private fun addHotPotatoBooks(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getHotPotatoCount() ?: return 0.0

        val hpb: Int
        val fuming: Int
        if (count <= 10) {
            hpb = count
            fuming = 0
        } else {
            hpb = 10
            fuming = count - 10
        }

        var totalPrice = 0.0

        val hpbPrice = HOT_POTATO_BOOK.getPrice() * hpb
        list.add(formatProgress("HPB's", hpb, max = 10, hpbPrice))
        totalPrice += hpbPrice

        if (fuming > 0) {
            val fumingPrice = FUMING_POTATO_BOOK.getPrice() * fuming
            list.add(formatProgress("Fuming", fuming, max = 5, fumingPrice))
            totalPrice += fumingPrice
        }

        return totalPrice
    }

    private fun addWetBook(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getWetBookCount() ?: return 0.0

        val price = WET_BOOK.getPrice() * count
        list.add(formatProgress("Wet Book", count, max = 5, price))
        return price
    }

    private fun addFarmingForDummies(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getFarmingForDummiesCount() ?: return 0.0

        val price = FARMING_FOR_DUMMIES.getPrice() * count
        list.add(formatProgress("Farming for Dummies", count, max = 5, price))
        return price
    }

    private fun addOverclocker(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getOverclockerCount() ?: return 0.0

        val price = OVERCLOCKER_3000.getPrice() * count
        list.add(formatProgress("Overclocker 3000", count, max = 10, price))
        return price
    }

    private fun addPolarvoidBook(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getPolarvoidBookCount() ?: return 0.0

        val price = POLARVOID_BOOK.getPrice() * count
        list.add(formatProgress("Polarvoid", count, max = 5, price))
        return price
    }

    private fun addPocketSackInASack(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getAppliedPocketSackInASack() ?: return 0.0

        val price = POCKET_SACK_IN_A_SACK.getPrice() * count
        list.add(formatProgress("Pocket Sack-in-a-Sack", count, max = 3, price))
        return price
    }

    private fun addBookwormBook(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getBookwormBookCount() ?: return 0.0

        val price = BOOKWORM_BOOK.getPrice() * count
        list.add(formatProgress("Bookworm's Favorite Book", count, max = 5, price))
        return price
    }

    private fun addSilex(stack: SafeItemStack, list: MutableList<String>): Double {
        val tier = stack.getSilexCount() ?: return 0.0

        val internalName = stack.getInternalName()
        val maxTier = if (internalName == STONK_PICKAXE) 4 else 5

        val price = SILEX.getPrice() * tier
        list.add(formatProgress("Silex", tier, maxTier, price))
        return price
    }

    private fun addTransmissionTuners(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getTransmissionTunerCount() ?: return 0.0

        val price = TRANSMISSION_TUNER.getPrice() * count
        list.add(formatProgress("Transmission Tuners", count, max = 4, price))
        return price
    }

    private fun addManaDisintegrators(stack: SafeItemStack, list: MutableList<String>): Double {
        val count = stack.getManaDisintegrators() ?: return 0.0

        val price = MANA_DISINTEGRATOR.getPrice() * count
        list.add(formatProgress("Mana Disintegrators", count, max = 10, price))
        return price
    }

    private fun formatProgress(label: String, have: Int, max: Int, price: Number): String {
        return "§7$label: §e$have§7/§e$max ${price.formatCoinWithBrackets()}"
    }

    private fun addCrimsonPrestige(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getInternalNameOrNull() ?: return 0.0
        if (!internalName.isKuudraArmor()) return 0.0
        val tierIndex = internalName.getArmorKuudraTier()?.takeIf { it > 1 } ?: return 0.0
        val armorTier = kuudraArmorTiers.getOrNull(tierIndex - 1) ?: return 0.0

        val allTiersCost = (1 until tierIndex).mapNotNull { index ->
            kuudraArmorTiers.getOrNull(index)?.let { tierName ->
                EstimatedItemValue.crimsonPrestigeCosts[tierName] ?: run {
                    ErrorManager.logErrorStateWithData(
                        "Could not find crimson prestige cost for ${stack.hoverName.formattedTextCompatLeadingWhiteLessResets()}",
                        "EstimatedItemValue has no crimsonPrestigeCosts for $tierName tier",
                        "internalName" to internalName,
                        "tierIndex" to tierIndex,
                        "armorTier" to armorTier,
                        "tierName" to tierName,
                        "crimsonPrestigeCosts" to EstimatedItemValue.crimsonPrestigeCosts,
                    )
                    return 0.0
                }
            }
        }.sumByKey()

        val (totalPrice, names) = getTotalAndNames(allTiersCost)

        list.add("§7Prestige Tier: ${armorTier.lowercase().allLettersFirstUppercase()} ${totalPrice.formatCoinWithBrackets()}")
        list.addAll(names)

        return totalPrice
    }

    private fun addStars(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getInternalNameOrNull() ?: return 0.0
        var totalStars = stack.getDungeonStarCount() ?: stack.getStarCount() ?: 0

        starChange.takeIf { it != 0 }?.let {
            list.add("[Debug] added stars: $it")
            totalStars += it
        }

        val (price, stars) = calculateStarPrice(internalName, totalStars) ?: return 0.0
        val (havingStars, maxStars) = stars

        val items = mutableMapOf<NeuInternalName, Number>()
        price.essencePrice.let {
            val essenceName = "ESSENCE_${it.essenceType}".toInternalName()
            val amount = it.essenceAmount
            items[essenceName] = amount
        }

        price.coinPrice.takeIf { it != 0L }?.let {
            items[NeuInternalName.SKYBLOCK_COIN] = it
        }

        for ((materialInternalName, amount) in price.itemPrice) {
            items[materialInternalName] = amount
        }
        val (totalPrice, names) = getTotalAndNames(items)

        list.add(formatProgress("Stars", havingStars, maxStars, totalPrice))
        val starMaterialCap: Int = config.starMaterialCap.get()
        list.addAll(names.take(starMaterialCap))
        return totalPrice
    }

    private fun calculateStarPrice(
        internalName: NeuInternalName,
        inputStars: Int,
    ): Pair<EssenceUtils.EssenceUpgradePrice, Pair<Int, Int>>? {
        var totalStars = inputStars
        val (price, maxStars) = if (internalName.isKuudraArmor()) {
            val tier = (internalName.getArmorKuudraTier() ?: 0) - 1
            totalStars += tier * 10

            var remainingStars = totalStars

            val removed = internalName.removeKuudraTier().asString()
            var maxStars = 0
            var finalPrice: EssenceUtils.EssenceUpgradePrice? = null

            val tiers = mutableMapOf<NeuInternalName, Int>()

            for ((id, _) in EssenceUtils.itemPrices) {
                if (!id.contains(removed)) continue
                tiers[id] = (id.getArmorKuudraTier() ?: 0) - 1

            }
            for ((id, _) in tiers.sorted()) {
                val prices = EssenceUtils.itemPrices[id].orEmpty()
                maxStars += prices.size
                if (remainingStars <= 0) continue

                val price = getPriceFor(prices, remainingStars) ?: return null
                finalPrice = finalPrice?.let { it + price } ?: price
                remainingStars -= prices.size
            }
            if (finalPrice == null) return null

            finalPrice to maxStars
        } else {
            val prices = internalName.getEssencePrices()
            if (totalStars == 0 || prices == null) return null

            (getPriceFor(prices, totalStars) ?: return null) to prices.size
        }
        val havingStars = totalStars.coerceAtMost(maxStars)

        return price to (havingStars to maxStars)
    }

    private fun getPriceFor(
        prices: Map<Int, EssenceUtils.EssenceUpgradePrice>,
        totalStars: Int,
    ): EssenceUtils.EssenceUpgradePrice? {
        var totalEssencePrice: EssenceUtils.EssencePrice? = null
        var totalCoinPrice = 0L
        val totalItemPrice = mutableMapOf<NeuInternalName, Int>()

        for ((tier, price) in prices) {
            if (tier > totalStars) break
            val essencePrice = price.essencePrice
            totalEssencePrice = totalEssencePrice?.let { it + essencePrice } ?: essencePrice

            price.coinPrice?.let {
                totalCoinPrice += it
            }
            for (entry in price.itemPrice) {
                totalItemPrice.addOrPut(entry.key, entry.value)
            }
        }
        totalEssencePrice ?: return null
        return EssenceUtils.EssenceUpgradePrice(totalEssencePrice, totalCoinPrice, totalItemPrice)
    }

    private fun addDrillUpgrades(stack: SafeItemStack, list: MutableList<String>): Double {
        val drillUpgrades = stack.getDrillUpgrades() ?: return 0.0

        val (totalPrice, names) = getTotalAndNames(drillUpgrades)
        if (names.isNotEmpty()) {
            list.add("§7Drill upgrades: " + totalPrice.formatCoin())
            list += names
        }
        return totalPrice
    }

    private fun addRodUpgrades(stack: SafeItemStack, list: MutableList<String>): Double {
        val rodUpgrades = stack.getRodParts()

        val (totalPrice, names) = getTotalAndNames(rodUpgrades)
        if (names.isNotEmpty()) {
            list.add("§7Rod upgrades: " + totalPrice.formatCoin())
            list += names
        }
        return totalPrice
    }

    private fun addAbilityScrolls(stack: SafeItemStack, list: MutableList<String>): Double {
        val abilityScrolls = stack.getAbilityScrolls() ?: return 0.0

        val (totalPrice, names) = getTotalAndNames(abilityScrolls)
        if (names.isNotEmpty()) {
            list.add("§7Ability Scrolls: " + totalPrice.formatCoin())
            list += names
        }
        return totalPrice
    }

    private fun addEnchantments(stack: SafeItemStack, list: MutableList<String>): Double {
        val (totalPrice, names) = stack.getEnchantmentItems() ?: return 0.0

        val enchantmentsCap: Int = config.enchantmentsCap.get()
        if (names.isEmpty()) return 0.0
        list.add("§7Enchantments: " + totalPrice.formatCoin())
        for ((i, name) in names.withIndex()) {
            if (i == enchantmentsCap) {
                val missing = names.size - enchantmentsCap
                list.add(" §7§o$missing more enchantments..")
                break
            }
            list.add(name)
        }
        return totalPrice
    }

    private fun addBoosters(stack: SafeItemStack, list: MutableList<String>): Double {
        val boosters = stack.readBoosters()
        if (boosters.isEmpty()) return 0.0

        val (totalPrice, names) = getTotalAndNames(boosters)

        if (names.isNotEmpty()) {
            list.add("§7Boosters: ${totalPrice.formatCoin()}")
            list += names
        }

        return totalPrice

    }

    private fun SafeItemStack.getEnchantmentItems(): Pair<Double, List<String>>? {
        val enchantments = getHypixelEnchantments() ?: return null
        val data = EstimatedItemValue.itemValueCalculationData ?: return null
        val items = fetchEnchantmentItems(enchantments, getInternalName(), data)
        return getTotalAndNames(items)
    }

    internal fun fetchEnchantmentItems(
        enchantments: Map<String, Int>,
        internalName: NeuInternalName,
        data: ItemValueCalculationDataJson,
        isBazaarItem: (NeuInternalName) -> Boolean = { it.isBazaarItem() },
    ): Map<NeuInternalName, Int> {

        val items = mutableMapOf<NeuInternalName, Int>()
        for ((rawName, rawLevel) in enchantments) {
            // efficiency 1-5 is cheap, 6-10 is handled by silex
            if (rawName == "efficiency") continue

            val isAlwaysActive = try {
                data.alwaysActiveEnchants.entries.any { (key, value) ->
                    val level = value.level
                    val internalNames = value.internalNames
                    key == rawName && level == rawLevel && internalNames.contains(internalName)
                }
            } catch (e: NullPointerException) {
                ErrorManager.logErrorWithData(
                    e, "Estimated Item value failed to properly show ${internalName.repoItemName}",
                    "openInventoryName" to InventoryUtils.openInventoryName(),
                    "internalName" to internalName,
                    "rawName" to rawName,
                    "rawLevel" to rawLevel,
                    "alwaysActiveEnchants" to data.alwaysActiveEnchants.entries,
                )
                false
            }
            if (isAlwaysActive) continue

            val endcapData = data.endcapEnchants
                ?.get(rawName)
                ?.takeIfNotEmpty()
            var level = rawLevel
            endcapData?.let {
                val minRequiredLevel = it.minOf { levelData -> levelData.requiredLevel }
                if (rawLevel >= minRequiredLevel) level = minRequiredLevel
            }

            var multiplier = 1

            when (rawName) {
                in data.onlyTierOnePrices if level in 2..5 -> {
                    multiplier = 2.intPow(level - 1)
                    level = 1
                }

                in data.onlyTierFivePrices if level in 6..10 -> {
                    multiplier = 2.intPow(level - 5)
                    if (multiplier > 1) level = 5
                }
            }
            if (internalName.startsWith("ENCHANTED_BOOK_BUNDLE_")) {
                multiplier = EstimatedItemValue.bookBundleAmount.getOrDefault(rawName, 5)
            }
            if (rawName in EstimatedItemValue.stackingEnchants.keys) level = 1

            endcapData?.let {
                it.forEach { levelData ->
                    val targetLevel = levelData.requiredLevel + 1
                    if (rawLevel >= targetLevel) items[levelData.endcapItem] = 1
                }
            }

            val enchantmentName = ItemNameResolver.fixEnchantmentName("$rawName;$level")

            if (isBazaarItem(enchantmentName)) {
                items[enchantmentName] = multiplier
            }
        }
        return items
    }

    private fun addGemstones(stack: SafeItemStack, list: MutableList<String>): Double {
        val gemstones = stack.getGemstones() ?: return 0.0

        val items = mutableMapOf<NeuInternalName, Int>()
        for (gemstone in gemstones) {
            val internalName = gemstone.getInternalName()
            val old = items[internalName] ?: 0
            items[internalName] = old + 1
        }

        val (totalPrice, names) = getTotalAndNames(items)
        if (names.isNotEmpty()) {
            list.add("§7Gemstones Applied: " + totalPrice.formatCoin())
            list += names
        }
        return totalPrice
    }

    private fun addGemstoneSlotUnlockCost(stack: SafeItemStack, list: MutableList<String>): Double {
        val unlockedSlots = stack.readUnlockedSlots() ?: return 0.0

        val items = mutableMapOf<NeuInternalName, Int>()
        val slots = EstimatedItemValue.gemstoneUnlockCosts[stack.getInternalName()] ?: return 0.0
        val slotNames = mutableListOf<String>()
        for ((key, value) in slots) {
            if (!unlockedSlots.contains(key)) continue

            for (ingredients in value) {
                val ingredient = PrimitiveIngredient(ingredients)
                val amount = ingredient.count.toInt()
                items.addOrPut(ingredient.internalName, amount)
            }

            val splitSlot = key.split("_") // e.g. SAPPHIRE_1
            val colorCode = SkyBlockItemModifierUtils.GemstoneSlotType.getColorCode(splitSlot[0])

            // e.g. SAPPHIRE_1 -> Sapphire Slot 2
            val displayName = splitSlot[0].lowercase(Locale.ENGLISH).replaceFirstChar(Char::uppercase) + " Slot" +
                // If the slot index is 0, we don't need to specify
                if (splitSlot[1] != "0") " " + (splitSlot[1].toInt() + 1) else ""

            slotNames.add("§$colorCode$displayName")
        }

        if (slotNames.isEmpty()) return 0.0

        val (totalPrice, names) = getTotalAndNames(items)
        list.add("§7Gemstone Slot Unlock Cost: " + totalPrice.formatCoin())

        list += names

        // TODO add toggle that is default enabled "show unlocked gemstone slot name
        list.add(" §7Unlocked slots: " + slotNames.joinToString("§7, "))

        return totalPrice
    }

    private fun getTotalAndNames(
        singleItems: List<NeuInternalName>,
    ): Pair<Double, List<String>> {
        return getTotalAndNames(singleItems.associateWith { 1 })
    }

    private fun getTotalAndNames(
        items: Map<NeuInternalName, Number>,
    ): Pair<Double, List<String>> {
        var totalPrice = 0.0
        val map = mutableMapOf<String, Double>()
        for ((internalName, amount) in items) {
            val price = internalName.getPriceOrNull()
            if (price != null) {
                totalPrice += price * amount.toDouble()
                map[internalName.getPriceName(amount, internalName.getPrice())] = price
            } else {
                val name = internalName.getNumberedName(amount)
                map[" $name §cUnknown price!"] = Double.MAX_VALUE
            }
        }
        return totalPrice to map.sortedDesc().keys.toList()
    }

    private fun addHelmetSkin(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getHelmetSkin() ?: return 0.0
        return addCosmetic(internalName, list, "Skin", config.ignoreHelmetSkins)
    }

    private fun addArmorDye(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getArmorDye() ?: return 0.0
        return addCosmetic(internalName, list, "Dye", config.ignoreArmorDyes)
    }

    private fun addRune(stack: SafeItemStack, list: MutableList<String>): Double {
        if (stack.getInternalName().isRune()) return 0.0
        val internalName = stack.getRune() ?: return 0.0

        return addCosmetic(internalName, list, "Rune", config.ignoreRunes)
    }

    private fun addCosmetic(
        internalName: NeuInternalName,
        list: MutableList<String>,
        label: String,
        shouldIgnorePrice: Property<Boolean>,
    ): Double {
        val price = internalName.getPrice()
        val name = internalName.getItemStackOrNull()?.repoItemName
        val displayName = name ?: "§c${internalName.asString()}"
        val gray = shouldIgnorePrice.get()

        list.add("§7$label: $displayName " + price.formatCoinWithBrackets(gray))
        if (name == null) {
            list.add("   §8(Not yet in NEU Repo)")
        }

        return if (shouldIgnorePrice.get()) 0.0 else price
    }

    private fun addEnrichment(stack: SafeItemStack, list: MutableList<String>): Double {
        val enrichmentName = stack.getEnrichment() ?: return 0.0
        val internalName = "TALISMAN_ENRICHMENT_$enrichmentName".toInternalName()

        val price = internalName.getPrice()
        val name = internalName.repoItemName
        list.add("§7Enrichment: $name ${price.formatCoinWithBrackets()}")
        return price
    }

    private fun addBaseItem(stack: SafeItemStack, list: MutableList<String>): Double {
        val internalName = stack.getInternalName().removeKuudraTier()
        val petLevelInclusiveInternalName = stack.getPetInternalNameWithLevel().removeKuudraTier()

        // ignore cases where players put bugged items in ah/trade/chest to break mods
        if (internalName == NeuInternalName.NONE) return 0.0

        var price = petLevelInclusiveInternalName.getPrice()
        if (price == -1.0) {
            price = 0.0
        }

        // If craft cost price is greater than npc price, and there is no ah/bz price, use craft cost instead
        internalName.getNpcPriceOrNull()?.let { npcPrice ->
            if (price == npcPrice) {
                internalName.getRawCraftCostOrNull()?.let { rawCraftPrice ->
                    if (rawCraftPrice > npcPrice) {
                        price = rawCraftPrice
                    }
                }
            }
        }
        val level = if (stack.getPetInternalNameWithLevel() != stack.getInternalName()) " LVL ${stack.getPetLevel()}" else ""

        val name = "${internalName.repoItemName}$level"
        if (internalName.startsWith("ENCHANTED_BOOK_BUNDLE_")) {
            list.add("§7Base item: $name")
            return 0.0
        }

        list.add("§7Base item: $name ${price.formatCoinWithBrackets()}")
        return price
    }

    private fun SafeItemStack.readNbtDump() = extraAttributes.getReadableNBTDump(includeLore = true).joinToString("\n")

    private fun SafeItemStack.readUnlockedSlots(): String? {
        // item have to contains gems.unlocked_slots NBT array for unlocked slot detection
        val unlockedSlots = getExtraAttributes()?.getCompoundOrDefault("gems")?.get("unlocked_slots")?.toString() ?: return null

        // TODO detection for old items which doesn't have gems.unlocked_slots NBT array
//        if (unlockedSlots == "null") return 0.0

        if (EstimatedItemValue.gemstoneUnlockCosts.isEmpty()) return null

        val internalName = getInternalName()
        if (internalName !in EstimatedItemValue.gemstoneUnlockCosts) {
            // Do not error out on items if their data was changed, or it is a known item with legacy slots.
            if (getLoreComponent().any { it.string.contains("This item has unused Gemstones!") }) return null
            if (internalName in EstimatedItemValue.hasLegacyGemstoneSlots) return null

            ErrorManager.logErrorStateWithData(
                "Could not find gemstone slot price for ${this.hoverName.formattedTextCompatLeadingWhiteLessResets()}",
                "EstimatedItemValue has no gemstoneUnlockCosts for $internalName",
                "internal name" to internalName,
                "gemstoneUnlockCosts" to EstimatedItemValue.gemstoneUnlockCosts,
                "item name" to hoverName.formattedTextCompatLeadingWhiteLessResets(),
                "item nbt" to readNbtDump(),
            )
            return null
        }

        return unlockedSlots
    }

    private fun SafeItemStack.readBoosters(): List<NeuInternalName> {
        val list = NbtCompat.getStringTagList(extraAttributes, "boosters")
        if (list.isEmpty) return emptyList()
        val boosters = mutableListOf<NeuInternalName>()
        for (i in 0 until list.size) {
            var internalName = list.getStringOrDefault(i)
            if (internalName.isBlank()) continue
            internalName += "_BOOSTER"
            boosters.add(internalName.toInternalName())
        }
        return boosters
    }

    private fun NeuInternalName.getPrice(): Double = getPrice(config.priceSource.get())
    private fun NeuInternalName.getPriceOrNull(): Double? = getPriceOrNull(config.priceSource.get())
}
