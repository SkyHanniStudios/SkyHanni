package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyCollectionDisplayConfig
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyCollectionDisplayConfig.HideCaught
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyCollectionDisplayConfig.TextPart
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyCollectionDisplayConfig.TrophySorting
import at.hannibal2.skyhanni.config.features.fishing.trophy.TrophyCollectionDisplayConfig.WhenToShow
import at.hannibal2.skyhanni.features.misc.items.EstimatedItemValue
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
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

/**
 * Generic on-screen collection display shared by Trophy Fish and Trophy Frogs. Subclasses are the
 * [at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule] objects that hold the event handlers and
 * provide the collection-specific details below.
 *
 * @param T the trophy enum the saved counts are stored under.
 */
@Suppress("TooManyFunctions")
abstract class TrophyCollectionDisplay<T : Trophy> {

    protected abstract val config: TrophyCollectionDisplayConfig
    protected abstract val trophies: List<T>
    protected abstract val data: Map<T, Map<TrophyRarity, Int>>?

    protected abstract val header: String
    protected abstract val posLabel: String
    protected abstract val collectionName: String
    protected abstract val dataSourceName: String

    protected abstract fun hoverInfo(trophy: T): String?
    protected abstract fun isOnIsland(): Boolean
    protected abstract fun holdingRod(): Boolean

    /** Whether the required trophy gear is worn. Only checked when [config].requireArmor is on. */
    protected abstract fun passesGearCheck(): Boolean

    /** Extra always-on render guard (e.g. hide while a treasure hook is active). */
    protected open fun canRenderExtra(): Boolean = true

    private val highlightTime = 5.seconds
    private val recentlyCaught = TimeLimitedCache<T, TrophyRarity>(highlightTime)
    private var display = emptyList<Renderable>()

    /** Call from the island-join handler: rebuilds shortly after joining, once data has loaded. */
    protected fun delayedIslandJoinUpdate() {
        DelayedRun.runDelayed(200.milliseconds) {
            update()
        }
    }

    /** Call from the trophy-caught handler: highlights the catch and rebuilds now and after the highlight expires. */
    protected fun onCaught(trophy: T, rarity: TrophyRarity) {
        recentlyCaught[trophy] = rarity
        update()
        DelayedRun.runDelayed(highlightTime + 100.milliseconds) {
            update()
        }
    }

    /** Call from the profile-join handler: drops the stale display before rebuilding for the new profile. */
    protected fun resetAndUpdate() {
        display = emptyList()
        update()
    }

    /** Hook run before every rebuild (e.g. to backfill missing entries). */
    protected open fun beforeUpdate() {}

    // Building the table measures text, which needs the render thread, so the rebuild can finish after this returns.
    fun update() = DelayedRun.runOrNextTick {
        if (!isEnabled()) return@runOrNextTick
        display = listOf(
            Renderable.text(header),
            Renderable.table(createTable(), ySpacing = config.extraSpace.get()),
        )
    }

    private fun createTable(): List<List<Renderable>> {
        val allCounts = data ?: return emptyList()
        if (allCounts.isEmpty()) return buildList {
            addSingleString("§cNo Trophy data found!")
            addSingleString("§eTalk to $dataSourceName to load the data!")
        }

        val missingRarity = config.onlyShowMissing.get().rarity
        val rows = trophies
            .filterNot { isCaught(allCounts[it].orEmpty(), missingRarity) }
            .sortedWith(compareBy { sortKey(it, allCounts[it].orEmpty()) })
            .let { if (config.reverseOrder.get()) it.reversed() else it }
            .map { createRow(it, allCounts[it].orEmpty()) }
        if (rows.isNotEmpty() || missingRarity == null) return rows

        return buildList {
            addSingleString("§eYou caught all ${missingRarity.formattedString} $collectionName")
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
        trophy: T,
        counts: Map<TrophyRarity, Int>,
    ): Comparable<*>? = when (val _: TrophySorting = config.sortingType.get()) {
        TrophySorting.ITEM_RARITY -> trophy.rarity
        TrophySorting.TOTAL_AMOUNT -> counts.values.sum()
        TrophySorting.BRONZE_AMOUNT -> counts[TrophyRarity.BRONZE] ?: 0
        TrophySorting.SILVER_AMOUNT -> counts[TrophyRarity.SILVER] ?: 0
        TrophySorting.GOLD_AMOUNT -> counts[TrophyRarity.GOLD] ?: 0
        TrophySorting.DIAMOND_AMOUNT -> counts[TrophyRarity.DIAMOND] ?: 0
        TrophySorting.HIGHEST_RARITY -> counts.filterValues { it > 0 }.keys.maxOrNull()
        TrophySorting.NAME -> trophy.displayName
    }

    private val TextPart.rarity: TrophyRarity?
        get() = when (this) {
            TextPart.BRONZE -> TrophyRarity.BRONZE
            TextPart.SILVER -> TrophyRarity.SILVER
            TextPart.GOLD -> TrophyRarity.GOLD
            TextPart.DIAMOND -> TrophyRarity.DIAMOND
            else -> null
        }

    private fun createRow(trophy: T, counts: Map<TrophyRarity, Int>): List<Renderable> {
        val tips = hoverInfo(trophy)?.split("\n")
        val highlighted = recentlyCaught[trophy]?.takeIf { config.highlightNew.get() }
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
                TextPart.ICON -> trophy.internalNames[TrophyRarity.BRONZE]?.let { Renderable.item(it) } ?: text("")
                TextPart.NAME -> text(trophy.coloredName)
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

    protected fun render() {
        if (!shouldRender()) return
        if (InventoryUtils.inAnyInventory()) {
            InventoryGuiScaleCompat.withOriginalHudScale { renderDisplay() }
        } else renderDisplay()
    }

    private fun renderDisplay() = config.position.renderRenderables(
        display,
        extraSpace = config.extraSpace.get(),
        posLabel = posLabel,
    )

    private fun shouldRender(): Boolean = isEnabled() &&
        isVisible() &&
        !EstimatedItemValue.isCurrentlyShowing() &&
        canRenderExtra() &&
        (!config.requireArmor.get() || passesGearCheck())

    private fun isVisible(): Boolean = when (val _: WhenToShow = config.whenToShow.get()) {
        WhenToShow.ALWAYS -> true
        WhenToShow.ONLY_IN_INVENTORY -> MinecraftCompat.screen is InventoryScreen
        WhenToShow.ONLY_WITH_ROD_IN_HAND -> holdingRod()
        WhenToShow.ONLY_WITH_KEYBIND -> config.keybind.isKeyHeld()
    }

    /** Registers config listeners; call from the subclass's onConfigLoad handler. */
    protected fun watchConfig() {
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
            ) {
                update()
            }
        }
    }

    private fun isEnabled() = isOnIsland() && config.enabled.get()
}
