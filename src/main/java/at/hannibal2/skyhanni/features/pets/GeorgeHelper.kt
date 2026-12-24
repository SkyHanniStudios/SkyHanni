package at.hannibal2.skyhanni.features.pets

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.features.commands.WikiManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryDetector
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemPriceUtils.getPriceOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.takeUnlessEmpty
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.PetUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object GeorgeHelper {

    private val config get() = SkyHanniMod.feature.misc.pets.tamingSixty
    private const val SPAWN_EGG_SLOT = 41

    private val patternGroup = RepoPattern.group("george.taming-sixty")

    /**
     * WRAPPED-REGEX-TEST: "  §dMythic Enderman"
     * WRAPPED-REGEX-TEST: "  §6Legendary Black Cat"
     * WRAPPED-REGEX-TEST: "  §5Epic Rift Ferret"
     * WRAPPED-REGEX-TEST: "  §5Epic Jellyfish"
     * WRAPPED-REGEX-TEST: "  §9Rare Frost Wisp"
     */
    private val neededPetPattern by patternGroup.pattern(
        "needed-pet.loreline",
        "(?i) *(?<fullThing>(?<tierColorCodes>§.)*(?<tier>(?:un)?common|rare|epic|legendary|mythic) (?<pet>[\\S ]+))",
    )

    /**
     * REGEX-TEST: Offer Pets
     */
    private val offerPetsInventoryMenuPattern by patternGroup.pattern(
        "offer-pets.inventory-menu",
        "Offer Pets",
    )

    init {
        InventoryDetector(
            onOpenInventory = { DelayedRun.runNextTick { checkInventoryItems() } },
        ) { offerPetsInventoryMenuPattern }
    }

    private var display = emptyList<Renderable>()

    private fun checkInventoryItems() {
        val item = InventoryUtils.getItemAtSlotIndex(SPAWN_EGG_SLOT)?.takeUnlessEmpty() ?: return

        constructDisplay(item.getLore())
    }

    private fun constructDisplay(lore: List<String>) {
        var totalCost = 0.0
        display = buildList {
            addString("§dTaming 60 Helper")
            lore.forEach { line ->
                neededPetPattern.matchMatcher(line) {
                    val petInfo = findCheapestPet(group("tier"), group("pet"))
                    if (petInfo.petPrice > 0) totalCost += petInfo.petPrice
                    add(petInfo.renderableInfo)
                }
            }
            addString("§7Total Cost: §6${totalCost.addSeparators()} coins")
        }
    }

    private fun findCheapestPet(tierName: String, petName: String): PetInfo {
        val colorlessPetName = petName.removeColor()
        val rarity = LorenzRarity.getByName(tierName.uppercase().replace(" ", "_")) ?: LorenzRarity.COMMON

        val (cheapestRarity, cheapestPrice) = findCheapestTier(colorlessPetName, rarity)

        val stack = Renderable.item(PetUtils.petWithRarityToInternalName(colorlessPetName, rarity))

        val formattedPet = "${cheapestRarity.chatColorCode}${cheapestRarity.formattedName} $petName"

        val clickableRenderable = if (cheapestPrice > 0) {
            val tips = mutableListOf(
                "§eClick to find a $formattedPet §eon the AH!",
                "§7(Make sure to adjust the rarity filter.)",
            )
            if (cheapestRarity < rarity) tips.add(
                "§7(Does not include costs to upgrade via Kat.)",
            )
            Renderable.clickable(
                text = " §7- $formattedPet: §6${cheapestPrice.addSeparators()} coins",
                tips = tips,
                onLeftClick = { HypixelCommands.auctionSearch("] $petName") },
            )
        } else {
            val wiki = WikiManager.wiki
            Renderable.clickable(
                text = " §7- $formattedPet: §cNo price found. §eSee the ${wiki.name}.",
                tips = listOf("§eView the ${wiki.name} article for $formattedPet§e."),
                onLeftClick = {
                    OSUtils.openBrowser(WikiManager.getSearchUrl("$petName Pet"))
                },
            )
        }

        return PetInfo(cheapestPrice, Renderable.horizontal(stack, clickableRenderable))
    }

    private fun findCheapestTier(petName: String, originalRarity: LorenzRarity): Pair<LorenzRarity, Double> = buildList {
        add(originalRarity)
        if (config.otherTiers) {
            originalRarity.oneBelow(logError = false)?.let { add(it) }
            if (originalRarity != LorenzRarity.MYTHIC) originalRarity.oneAbove(logError = false)?.let { add(it) }
        }
    }.mapNotNull { rarity ->
        PetUtils.petWithRarityToInternalName(petName, rarity).getPriceOrNull()?.let { rarity to it }
    }.minByOrNull { it.second } ?: (originalRarity to -1.0)

    private data class PetInfo(
        var petPrice: Double,
        var renderableInfo: HorizontalContainerRenderable,
    )

    @HandleEvent(onlyOnIsland = IslandType.HUB)
    fun onChestGuiRender() {
        if (!config.enabled) return
        if (display.isEmpty()) return
        config.position.renderRenderables(display, posLabel = "Taming 60 Helper")
    }

    @HandleEvent
    fun onInventoryClose() {
        display = emptyList()
    }
}
