package at.hannibal2.skyhanni.config.features.dev

import at.hannibal2.skyhanni.utils.ItemPriceUtils.getNpcPriceOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getRawCraftCostOrNull
import at.hannibal2.skyhanni.utils.ItemPriceUtils.isAuctionHouseItem
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemRarityOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getRawBaseStats
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi.getBazaarData
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getItemUuid

enum class DebugInfoCategory(
    val displayName: String,
    private val getDetails: (SafeItemStack) -> List<String>,
) {
    INTERNAL_NAME("Show Internal Name", { item ->
        item.getInternalName()
            .takeIf { it != NeuInternalName.NONE }
            ?.let { listOf(it.asString()) }
            .orEmpty()
    }),
    ITEM_RARITY("Show Item Rarity", { item ->
        listOf(item.getItemRarityOrNull().toString())
    }),
    ITEM_CATEGORY("Show Item Category", { item ->
        listOf(item.getItemCategoryOrNull()?.name ?: "UNCLASSIFIED")
    }),
    ITEM_NAME("Show Item Name", { item ->
        item.getInternalName()
            .takeIf { it != NeuInternalName.NONE }
            ?.let { listOf("'${item.repoItemName}§7'") }
            ?: listOf("no item.")
    }),
    NPC_PRICE("Show NPC Price", { item ->
        item.getInternalNameOrNull()?.getNpcPriceOrNull()
            ?.let { listOf(it.addSeparators()) }.orEmpty()
    }),
    BASE_VALUES("Show Base Values", { item ->
        item.getInternalNameOrNull()?.getRawBaseStats()
            ?.takeIf { it.isNotEmpty() }
            ?.let { stats ->
                buildList {
                    add("Base stats:")
                    stats.forEach { (name, value) -> add("$name: $value") }
                }
            }.orEmpty()
    }),
    CRAFT_PRICE("Show Craft Price", { item ->
        item.getInternalNameOrNull()?.getRawCraftCostOrNull()
            ?.let { listOf(it.addSeparators()) }.orEmpty()
    }),
    BZ_PRICE("Show BZ Price", { item ->
        item.getInternalNameOrNull()?.getBazaarData()?.let {
            listOf(
                "instantSellPrice: ${it.instantSellPrice.addSeparators()}",
                "instantBuyPrice: ${it.instantBuyPrice.addSeparators()}",
            )
        }.orEmpty()
    }),
    BIN_PRICE("Show Bin Price", { item ->
        item.getInternalNameOrNull()
            ?.takeIf { it.isAuctionHouseItem() }
            ?.let { listOf(it.getPrice().addSeparators()) }
            .orEmpty()
    }),
    ITEM_UUID("Show Item UUID", { item ->
        item.getItemUuid()?.let { listOf("'$it'") }.orEmpty()
    }),
    ;

    fun getTooltipDetails(item: SafeItemStack): List<String> =
        getDetails(item).map { "§7$name: $it" }

    override fun toString(): String = displayName
}
