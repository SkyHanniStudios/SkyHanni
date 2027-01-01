package at.hannibal2.skyhanni.config.features.fishing.trophy

import at.hannibal2.skyhanni.config.core.config.Position
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.observer.Property

// TODO: make this a base class once the config tooling also reads inherited @Expose fields
@Suppress("StorageNeedsExpose")
interface TrophyCollectionDisplayConfig {
    val enabled: Property<Boolean>
    val whenToShow: Property<WhenToShow>
    val keybind: InputConstants.Key
    val requireArmor: Property<Boolean>
    val highlightNew: Property<Boolean>
    val extraSpace: Property<Int>
    val sortingType: Property<TrophySorting>
    val reverseOrder: Property<Boolean>
    val textOrder: Property<MutableList<TextPart>>
    val showCross: Property<Boolean>
    val showCheckmark: Property<Boolean>
    val onlyShowMissing: Property<HideCaught>
    val showCaughtHigher: Property<Boolean>
    val position: Position

    enum class WhenToShow(private val displayName: String) {
        ALWAYS("Always"),
        ONLY_IN_INVENTORY("In inventory"),
        ONLY_WITH_ROD_IN_HAND("Rod in hand"),
        ONLY_WITH_KEYBIND("On keybind"),
        ;

        override fun toString() = displayName
    }

    enum class TrophySorting(private val displayName: String) {
        ITEM_RARITY("Item Rarity"),
        TOTAL_AMOUNT("Total Amount"),
        BRONZE_AMOUNT("Bronze Amount"),
        SILVER_AMOUNT("Silver Amount"),
        GOLD_AMOUNT("Gold Amount"),
        DIAMOND_AMOUNT("Diamond Amount"),
        HIGHEST_RARITY("Highest Rarity"),
        NAME("Name Alphabetical"),
        ;

        override fun toString() = displayName
    }

    enum class TextPart(private val displayName: String) {
        ICON("Icon"),
        NAME("Name"),
        BRONZE("Amount Bronze"),
        SILVER("Amount Silver"),
        GOLD("Amount Gold"),
        DIAMOND("Amount Diamond"),
        TOTAL("Amount Total"),
        ;

        override fun toString() = displayName
    }

    enum class HideCaught(private val displayName: String) {
        NONE("Show All"),
        BRONZE("§8Bronze"),
        SILVER("§7Silver"),
        GOLD("§6Gold"),
        DIAMOND("§bDiamond"),
        ;

        override fun toString() = displayName
    }
}
