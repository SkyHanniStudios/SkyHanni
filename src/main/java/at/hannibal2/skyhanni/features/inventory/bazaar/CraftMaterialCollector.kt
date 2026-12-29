package at.hannibal2.skyhanni.features.inventory.bazaar

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ItemBuyApi.buy
import at.hannibal2.skyhanni.api.ItemBuyApi.createBuyTip
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.features.inventory.bazaar.BazaarApi.isBazaarItem
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConfigUtils.jumpToEditor
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPrice
import at.hannibal2.skyhanni.utils.ItemPriceUtils.isAuctionHouseItem
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.PrimitiveItemStack
import at.hannibal2.skyhanni.utils.PrimitiveItemStack.Companion.makePrimitiveStack
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable

@SkyHanniModule
object CraftMaterialCollector {

    private val config get() = SkyHanniMod.feature.inventory.bazaar

    private val materialSlots = listOf(10, 11, 12, 19, 20, 21, 28, 29, 30)

    private var inRecipeInventory = false
    private var purchasing = false
    private var display = emptyList<Renderable>()
    private var neededMaterials = emptyList<PrimitiveItemStack>()
    private var multiplier = 1

    private val constantMultipliers = listOf(1, 5, 16, 32, 64, 512)
    private val multiplierList: List<Int> get() {
        val customMultiplier = config.customCraftMaterialsMultiplier.get().toInt()
        return constantMultipliers + listOfNotNull(customMultiplier.takeIf { it > 1 })
    }

    @HandleEvent
    private fun onConfigLoad(event: ConfigLoadEvent) {
        config.customCraftMaterialsMultiplier.whenChanged { old, new ->
            if (old.toInt() == multiplier) multiplier = new.toInt()
            updateDisplay()
        }
    }

    @HandleEvent
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!isEnabled()) return
        val items = event.inventoryItems
        val correctItem = items[23]?.hoverName?.string == "Crafting Table"
        val correctSuperCraftItem = items[32]?.hoverName?.string == "Supercraft"

        inRecipeInventory = correctSuperCraftItem && correctItem && !purchasing
        if (!inRecipeInventory) return

        val recipeName = items[25]?.repoItemName ?: return
        showRecipe(calculateMaterialsNeeded(event.inventoryItemsPrimitive), recipeName)
    }

    private fun showRecipe(
        recipeMaterials: List<PrimitiveItemStack>,
        recipeName: String,
    ) {
        val neededMaterials = mutableListOf<PrimitiveItemStack>()
        display = buildList {
            val totalPrice = calculateTotalPrice(recipeMaterials, 1)
            addString("§7Craft $recipeName §7(§6${totalPrice.shortFormat()}§7)")
            for (item in recipeMaterials) {
                val material = item.internalName
                val amount = item.amount
                var text = "§8${amount.addSeparators()}x " + material.repoItemName
                if (material.isBazaarItem() || material.isAuctionHouseItem()) {
                    neededMaterials.add(item)
                    text += " §6${(material.getPrice() * amount).shortFormat()}"
                }
                addString(text)
            }
            if (neededMaterials.isNotEmpty()) {
                add(
                    Renderable.clickable(
                        "§eAdd to craft material collector!",
                        tips = listOf("§eClick here to get help purchasing the items!"),
                        onLeftClick = {
                            addToPurchasing(neededMaterials)
                        },
                    ),
                )
            }
        }
    }

    private fun calculateMaterialsNeeded(items: Map<Int, PrimitiveItemStack>): List<PrimitiveItemStack> {
        val recipeMaterials = mutableMapOf<NeuInternalName, Int>()
        for (slot in materialSlots) {
            val item = items[slot] ?: continue
            val internalName = item.internalName
            recipeMaterials.addOrPut(internalName, item.amount)
        }
        return recipeMaterials.map { it.key.makePrimitiveStack(it.value) }
    }

    private fun addToPurchasing(neededMaterials: List<PrimitiveItemStack>) {
        this.neededMaterials = neededMaterials
        this.multiplier = 1
        purchasing = true
        updateDisplay()
    }

    private fun updateDisplay() {
        display = buildList {
            addString("§7Buy items:")
            for ([material, amount] in neededMaterials) {
                val priceMultiplier = amount * multiplier
                val itemName = material.repoItemName
                val text = "§8${priceMultiplier.addSeparators()}x " + itemName + " §6${
                    (material.getPrice() * priceMultiplier).shortFormat(false)
                }"
                add(
                    Renderable.clickable(
                        text,
                        tips = material.createBuyTip(),
                        onLeftClick = { material.buy(priceMultiplier) },
                    ),
                )
            }
            add(
                Renderable.clickable(
                    "§eStop!",
                    tips = listOf("§eClick here to stop this view!"),
                    onLeftClick = {
                        purchasing = false
                        display = emptyList()
                    },
                ),
            )
            addMultipliers()
        }
    }

    private fun MutableList<Renderable>.addMultipliers() {
        val customMultiplier = config.customCraftMaterialsMultiplier.get().toInt()
        for ((i, m) in multiplierList.withIndex()) {
            val isThisMultiply = m == multiplier
            val isThisCustomMultiplier = (m == customMultiplier) && i == multiplierList.size - 1
            val nameColor = if (isThisMultiply) "§a" else "§e"
            val priceColor = if (isThisMultiply) "§6" else "§7"
            val price = priceColor + calculateTotalPrice(neededMaterials, m).shortFormat()
            val prefix = if (isThisCustomMultiplier) "Custom: " else ""
            val text = "$prefix${nameColor}Multiply x$m $price"
            if (!isThisMultiply) {
                add(
                    Renderable.clickable(
                        text,
                        tips = listOf("§eClick here to multiply the items needed times $m!") +
                            listOfNotNull(if (isThisCustomMultiplier) "§eShift-click to change this multiplier!" else null),
                        onLeftClick = {
                            if (isThisCustomMultiplier && KeyboardManager.isConfigModifyKeyDown()) {
                                config::customCraftMaterialsMultiplier.jumpToEditor()
                            } else {
                                multiplier = m
                                updateDisplay()
                            }
                        },
                    ),
                )
            } else {
                addString(text)
            }
        }
    }

    private fun calculateTotalPrice(neededMaterials: List<PrimitiveItemStack>, multiplier: Int): Double =
        neededMaterials.sumOf { it.internalName.getPrice() * it.amount * multiplier }

    @HandleEvent
    fun onInventoryClose(event: InventoryCloseEvent) {
        inRecipeInventory = false
    }

    @HandleEvent
    fun onChestGuiRender(event: GuiRenderEvent.ChestGuiOverlayRenderEvent) {
        if (!isEnabled()) return
        if (!inRecipeInventory && !purchasing) return

        config.craftMaterialsFromBazaarPosition.renderRenderables(display, posLabel = "Craft Material Collector")
    }

    fun isEnabled() = SkyBlockUtils.inSkyBlock && config.craftMaterialsFromBazaar

}
