package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.TrophyFishDisplayConfig.HideCaught
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.TrophyFishDisplayConfig.TextPart
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.TrophyFishDisplayConfig.TrophySorting
import at.hannibal2.skyhanni.config.features.fishing.trophyfishing.TrophyFishDisplayConfig.WhenToShow
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.fishing.TrophyFishCaughtEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValue
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addSingleString
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import at.hannibal2.skyhanni.utils.compat.InventoryGuiScaleCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.table.TableRenderable.Companion.table
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object TrophyFishDisplay {
    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.display

    private val HIGHLIGHT_TIME = 5.seconds
    private val recentlyCaught = TimeLimitedCache<TrophyFish, TrophyRarity>(HIGHLIGHT_TIME)

    private var display = emptyList<Renderable>()

    @HandleEvent(onlyOnIsland = CRIMSON_ISLE)
    private fun onIslandJoin() {
        DelayedRun.runDelayed(200.milliseconds) { loadAndUpdate() }
    }

    @HandleEvent
    private fun onProfileJoin() {
        display = emptyList()
        DelayedRun.runDelayed(200.milliseconds) { loadAndUpdate() }
    }

    private fun loadAndUpdate() {
        TrophyFishManager.loadMissingTrophyFish()
        update()
    }

    @HandleEvent
    private fun onTrophyFishCaught(event: TrophyFishCaughtEvent<*>) {
        recentlyCaught[event.virtual.entry] = event.rarity
        loadAndUpdate()
        DelayedRun.runDelayed(HIGHLIGHT_TIME + 100.milliseconds) { update() }
    }

    @HandleEvent
    private fun onConfigLoad() {
        with(config) {
            ConditionalUtils.onToggle(
                enabled,
                highlightNew,
                extraSpace,
                sortingType,
                reverseOrder,
                textOrder,
                showCross,
                showCheckmark,
                onlyShowMissing,
                showCaughtHigher,
                requireArmor,
            ) { loadAndUpdate() }
        }
    }

    // Building the table measures text, which needs the render thread, so the rebuild can finish after this returns.
    fun update() = DelayedRun.runOrNextTick {
        if (!isEnabled()) return@runOrNextTick
        display = listOf(
            Renderable.text("§e§lTrophy Fish Display"),
            Renderable.table(createTable(), ySpacing = config.extraSpace.get()),
        )
    }

    private fun createTable(): List<List<Renderable>> {
        val allCounts = TrophyFishManager.caughtTrophyFish ?: return emptyList()
        if (allCounts.isEmpty()) return buildList {
            addSingleString("§cNo Trophy data found!")
            addSingleString("§eTalk to Odger to load the data!")
        }

        val missingRarity = config.onlyShowMissing.get().rarity
        val rows = TrophyFish.entries
            .filterNot { isCaught(allCounts[it].orEmpty(), missingRarity) }
            .sortedWith(compareBy { sortKey(it, allCounts[it].orEmpty()) })
            .let { if (config.reverseOrder.get()) it.reversed() else it }
            .map { createRow(it, allCounts[it].orEmpty()) }
        if (rows.isNotEmpty() || missingRarity == null) return rows

        return buildList {
            addSingleString("§eYou caught all ${missingRarity.formattedString} Trophy Fishes")
            if (missingRarity != TrophyRarity.DIAMOND) {
                addSingleString("§cChange §eOnly Show Missing §cin the config to show more.")
            }
        }
    }

    private fun isCaught(counts: Map<TrophyRarity, Int>, atLeast: TrophyRarity?): Boolean {
        atLeast ?: return false
        val rarities = if (config.showCaughtHigher.get()) listOf(atLeast) else TrophyRarity.entries.filter { it >= atLeast }
        return rarities.any { (counts[it] ?: 0) > 0 }
    }

    private fun sortKey(
        fish: TrophyFish,
        counts: Map<TrophyRarity, Int>,
    ): Comparable<*>? = when (val _: TrophySorting = config.sortingType.get()) {
        TrophySorting.ITEM_RARITY -> fish.rarity
        TrophySorting.TOTAL_AMOUNT -> counts.values.sum()
        TrophySorting.BRONZE_AMOUNT -> counts[TrophyRarity.BRONZE] ?: 0
        TrophySorting.SILVER_AMOUNT -> counts[TrophyRarity.SILVER] ?: 0
        TrophySorting.GOLD_AMOUNT -> counts[TrophyRarity.GOLD] ?: 0
        TrophySorting.DIAMOND_AMOUNT -> counts[TrophyRarity.DIAMOND] ?: 0
        TrophySorting.HIGHEST_RARITY -> counts.filterValues { it > 0 }.keys.maxOrNull()
        TrophySorting.NAME -> fish.displayName
    }

    private val TextPart.rarity: TrophyRarity?
        get() = when (this) {
            TextPart.BRONZE -> TrophyRarity.BRONZE
            TextPart.SILVER -> TrophyRarity.SILVER
            TextPart.GOLD -> TrophyRarity.GOLD
            TextPart.DIAMOND -> TrophyRarity.DIAMOND
            else -> null
        }

    private fun createRow(fish: TrophyFish, counts: Map<TrophyRarity, Int>): List<Renderable> {
        val tips = TrophyFishApi.hoverInfo(fish)?.split("\n")
        val highlighted = recentlyCaught[fish]?.takeIf { config.highlightNew.get() }
        val totalColor = if (highlighted != null) "§a" else "§5"

        fun text(string: String): Renderable = Renderable.text(string).let { text ->
            tips?.let { Renderable.hoverTips(text, tips = it) } ?: text
        }

        fun amount(rarity: TrophyRarity): Renderable {
            val color = if (rarity == highlighted) "§a" else rarity.formatCode
            return text(formatAmount(counts[rarity] ?: 0, color))
        }

        return config.textOrder.get().map { part ->
            part.rarity?.let(::amount) ?: when (part) {
                TextPart.ICON -> fish.internalNames[TrophyRarity.BRONZE]?.let { Renderable.item(it) } ?: text("")
                TextPart.NAME -> text(fish.coloredName)
                else -> text("$totalColor${counts.values.sum().addSeparators()}")
            }
        }
    }

    private fun formatAmount(amount: Int, color: String): String = when {
        amount == 0 && config.showCross.get() -> "§c✖"
        amount > 0 && config.showCheckmark.get() -> "$color§l✔"
        else -> "$color${amount.addSeparators()}"
    }

    private val HideCaught.rarity: TrophyRarity?
        get() = when (this) {
            HideCaught.NONE -> null
            HideCaught.BRONZE -> TrophyRarity.BRONZE
            HideCaught.SILVER -> TrophyRarity.SILVER
            HideCaught.GOLD -> TrophyRarity.GOLD
            HideCaught.DIAMOND -> TrophyRarity.DIAMOND
        }

    @HandleEvent
    private fun onGuiRenderTop() {
        if (!shouldRender()) return
        if (InventoryUtils.inAnyInventory()) {
            InventoryGuiScaleCompat.withOriginalHudScale { render() }
        } else render()
    }

    private fun render() = config.position.renderRenderables(
        display,
        extraSpace = config.extraSpace.get(),
        posLabel = "Trophy Fishing Display",
    )

    private fun shouldRender(): Boolean = isEnabled() &&
        isVisible() &&
        !EstimatedItemValue.isCurrentlyShowing() &&
        !FishingApi.hasTreasureHook &&
        (!config.requireArmor.get() || FishingApi.isTrophyFishing())

    private fun isVisible(): Boolean = when (val _: WhenToShow = config.whenToShow.get()) {
        WhenToShow.ALWAYS -> true
        WhenToShow.ONLY_IN_INVENTORY -> MinecraftCompat.screen is InventoryScreen
        WhenToShow.ONLY_WITH_ROD_IN_HAND -> FishingApi.holdingLavaRod
        WhenToShow.ONLY_WITH_KEYBIND -> config.keybind.isKeyHeld()
    }

    private fun isEnabled() = (IslandType.CRIMSON_ISLE.isInIsland() || SkyBlockUtils.isStrandedProfile) && config.enabled.get()

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        val base = "fishing.trophyFishing.display"
        event.move(94, "$base.requireHunterArmor", "$base.requireArmor")
    }
}
