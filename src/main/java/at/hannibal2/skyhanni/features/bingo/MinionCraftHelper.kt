package at.hannibal2.skyhanni.features.bingo

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.hasHypixelEnchantments
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatPercentage
import at.hannibal2.skyhanni.utils.NumberUtil.romanToDecimalIfNecessary
import at.hannibal2.skyhanni.utils.PrimitiveIngredient.Companion.toPrimitiveItemStacks
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.ThrottledRun
import at.hannibal2.skyhanni.utils.TimeUtils.ticks
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import com.google.gson.JsonArray
import com.google.gson.JsonObject

@SkyHanniModule
object MinionCraftHelper {

    private val config get() = SkyHanniMod.feature.event.bingo

    private val patternGroup = RepoPattern.group("bingo.minion")

    /**
     * REGEX-TEST: Sheep Minion X
     * REGEX-TEST: Wheat Minion IV
     */
    private val minionNamePattern by patternGroup.pattern(
        "name",
        "(?<name>.*) Minion (?<number>.*)",
    )

    /**
     * REGEX-TEST: (1/3) Crafted Minions
     * REGEX-TEST: (2/3) Crafted Minions
     * REGEX-TEST: (3/3) Crafted Minions
     */
    private val craftedMinionsInventoryPattern by patternGroup.pattern(
        "inventory",
        "(?:\\(\\d/\\d\\) )?Crafted Minions",
    )

    private var display = emptyList<Renderable>()
    private val tierOneMinions = mutableListOf<NeuInternalName>()
    private val tierOneMinionsDone get() = BingoApi.bingoStorage.tierOneMinionsDone
    private val allIngredients = mutableListOf<NeuInternalName>()
    private val alreadyNotified = mutableListOf<String>()

    @HandleEvent
    fun onWorldChange() {
        alreadyNotified.clear()
    }

    private val updater = ThrottledRun(3.ticks, ::update)

    @HandleEvent
    private fun onConfigLoad() {
        ConditionalUtils.onToggle(config.minionCraftHelperEnabled, config.minionCraftHelperProgressFirst) { updater.request() }
    }

    @HandleEvent
    private fun onOwnInventoryChange() = updater.request()

    @HandleEvent
    private fun onBingoProfileChange() = updater.request()

    private fun update() {
        if (!SkyBlockUtils.isBingoProfile) return
        if (!config.minionCraftHelperEnabled.get()) return

        val mainInventory = InventoryUtils.getItemsInOwnInventory()
        val hasMinionInInventory = mainInventory.any { isMinionName(it.hoverName.string) }
        val [minions, otherItems] = loadFromInventory(mainInventory)

        display = if (hasMinionInInventory || minions.isNotEmpty()) drawDisplay(minions, otherItems) else emptyList()
    }

    private fun drawDisplay(
        minions: MutableMap<String, NeuInternalName>,
        otherItems: MutableMap<NeuInternalName, Int>,
    ): MutableList<Renderable> {
        val newDisplay = mutableListOf<Renderable>()
        for ([minionName, minionId] in minions) {
            minionNamePattern.matchMatcher(minionName) {
                val cleanName = group("name").removeColor()
                val number = group("number").romanToDecimalIfNecessary()
                addMinion(cleanName, number, minionId, otherItems, newDisplay)
            }
        }
        return newDisplay
    }

    private fun loadFromInventory(
        mainInventory: List<SafeItemStack>,
    ): Pair<MutableMap<String, NeuInternalName>, MutableMap<NeuInternalName, Int>> {
        init()

        val minions = mutableMapOf<String, NeuInternalName>()
        val otherItems = mutableMapOf<NeuInternalName, Int>()

        for (item in mainInventory) {
            val name = item.cleanName
            val rawId = item.getInternalName()
            if (isMinionName(name)) {
                minions[name] = rawId
            }
        }

        val allMinions = tierOneMinions.toMutableList()
        minions.values.mapTo(allMinions) { it.addOneToId() }

        for (item in mainInventory) {
            val name = item.cleanName
            if (item.hasHypixelEnchantments()) continue
            val rawId = item.getInternalName()
            if (!isMinionName(name)) {
                if (!allIngredients.contains(rawId)) continue
                if (!isAllowed(allMinions, rawId)) continue

                val [itemId, multiplier] = NeuItems.getPrimitiveMultiplier(rawId)
                val old = otherItems.getOrDefault(itemId, 0)
                otherItems[itemId] = old + item.count * multiplier
            }
        }

        FirstMinionTier.firstMinionTier(otherItems, minions, tierOneMinions, tierOneMinionsDone)
        return Pair(minions, otherItems)
    }

    private fun isAllowed(allMinions: List<NeuInternalName>, internalName: NeuInternalName): Boolean {
        val primitiveStack = NeuItems.getPrimitiveMultiplier(internalName)
        for (minion in allMinions) {
            val recipes = NeuItems.getRecipes(minion)

            for (recipe in recipes) {
                for (ingredient in recipe.ingredients) {
                    val ingredientInternalName = ingredient.internalName
                    if (ingredientInternalName == internalName) return true

                    val ingredientPrimitive = NeuItems.getPrimitiveMultiplier(ingredientInternalName)
                    if (primitiveStack.internalName == ingredientPrimitive.internalName &&
                        primitiveStack.amount < ingredientPrimitive.amount
                    ) return true
                }
            }
        }
        return false
    }

    // TODO add neu repo reload support
    private fun init() {
        if (tierOneMinions.isNotEmpty()) return

        allIngredients.clear()

        for (internalName in NeuItems.allNeuRepoInternalNames()) {
            if (internalName.endsWith("_GENERATOR_1")) {
                if (internalName == "REVENANT_GENERATOR_1".toInternalName() ||
                    internalName == "TARANTULA_GENERATOR_1".toInternalName() ||
                    internalName == "VOIDLING_GENERATOR_1".toInternalName() ||
                    internalName == "INFERNO_GENERATOR_1".toInternalName() ||
                    internalName == "VAMPIRE_GENERATOR_1".toInternalName()
                ) continue
                tierOneMinions.add(internalName)
            }

            if (internalName.contains("_GENERATOR_")) {
                for (recipe in NeuItems.getRecipes(internalName)) {
                    if (!recipe.isCraftingRecipe()) continue

                    for (ingredient in recipe.ingredients) {
                        val id = ingredient.internalName
                        if (!id.contains("_GENERATOR_") && !allIngredients.contains(id)) {
                            allIngredients.add(id)
                        }
                    }
                }
            }
        }
    }

    private fun addMinion(
        name: String,
        minionTier: Int,
        minionId: NeuInternalName,
        otherItems: MutableMap<NeuInternalName, Int>,
        newDisplay: MutableList<Renderable>,
    ) {
        val nextTier = minionTier + 1
        val minionName = "§9$name Minion $nextTier"
        newDisplay.addString(minionName)
        val nextMinionId = minionId.addOneToId()
        for (recipe in NeuItems.getRecipes(nextMinionId)) {
            if (!recipe.isCraftingRecipe()) continue
            val output = recipe.output ?: continue
            if (!output.internalName.contains("_GENERATOR_")) continue
            val map = mutableMapOf<NeuInternalName, Int>()
            for ([itemId, count] in recipe.ingredients.toPrimitiveItemStacks()) {
                if (minionId != itemId) {
                    map.addOrPut(itemId, count)
                }
            }
            var allDone = true
            for ([rawId, need] in map) {
                val [itemId, multiplier] = NeuItems.getPrimitiveMultiplier(rawId)
                val needAmount = need * multiplier
                val have = otherItems.getOrDefault(itemId, 0)
                val percentage = have.toDouble() / needAmount
                val itemName = rawId.repoItemName
                val isTool = itemId.startsWith("WOOD_")
                if (percentage >= 1) {
                    val color = if (isTool) "§7" else "§a"
                    newDisplay.addString("  $itemName§8: ${color}DONE")
                    otherItems[itemId] = have - needAmount
                } else {
                    if (!config.minionCraftHelperProgressFirst.get() && !isTool && minionId.endsWith("_0")) {
                        newDisplay.removeLast()
                        return
                    }
                    val format = percentage.formatPercentage()
                    val haveFormat = have.addSeparators()
                    val needFormat = needAmount.addSeparators()
                    newDisplay.addString("$itemName§8: §e$format §8(§7$haveFormat§8/§7$needFormat§8)")
                    allDone = false
                }
            }
            newDisplay.addString(" ")
            if (allDone) {
                addMinion(name, nextTier, nextMinionId, otherItems, newDisplay)
                notify(minionName)
            }
        }
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!SkyBlockUtils.isBingoProfile) return
        if (!config.minionCraftHelperEnabled.get()) return

        val display = display.takeIfNotEmpty() ?: return
        config.minionCraftHelperPos.renderRenderables(display, posLabel = "Minion Craft Helper")
    }

    private fun notify(minionName: String) {
        if (alreadyNotified.contains(minionName)) return

        TitleManager.sendTitle("Can craft $minionName")
        alreadyNotified.add(minionName)
    }

    private fun NeuInternalName.addOneToId(): NeuInternalName {
        val lastText = asString().split("_").last()
        val next = lastText.toInt() + 1
        return replace(lastText, "" + next)
    }

    private fun isMinionName(itemName: String) = itemName.contains(" Minion ") && !itemName.contains(" Minion Skin")

    @HandleEvent
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!SkyBlockUtils.isBingoProfile) return
        if (!craftedMinionsInventoryPattern.matches(event.inventoryName)) return

        for (b in event.inventoryItems.values) {
            val name = b.hoverName.formattedTextCompatLeadingWhiteLessResets()
            if (!name.startsWith("§e")) continue
            val internalName = NeuInternalName.fromItemName("$name I")
                .replace("MINION", "GENERATOR").replace(";", "_").replace("CAVE_SPIDER", "CAVESPIDER")
            tierOneMinionsDone.add(internalName)
        }
        DelayedRun.runOrNextTick(updater::request)
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.transform(26, "#player.bingoSessions") { element ->
            for ([_, data] in element.asJsonObject.entrySet()) {
                fixTierOneMinions(data.asJsonObject)
            }
            element
        }
    }

    private fun fixTierOneMinions(data: JsonObject) {
        val uniqueEntries = mutableSetOf<String>()
        val newList = JsonArray()
        var counter = 0
        for (entry in data["tierOneMinionsDone"].asJsonArray) {
            val name = entry.asString
            if (!name.startsWith("INTERNALNAME:") && uniqueEntries.add(name)) {
                newList.add(entry)
            } else {
                counter++
            }
        }
        if (counter > 0) {
            SkyHanniLogger.logger.info("Removed $counter wrong entries in fixTierOneMinions.")
        }
        data.add("tierOneMinionsDone", newList)
    }
}
