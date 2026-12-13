package at.hannibal2.skyhanni.config.features.garden.visitor

import at.hannibal2.skyhanni.config.FeatureToggle
import at.hannibal2.skyhanni.config.core.config.Position
import com.google.gson.annotations.Expose
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDraggableList
import io.github.notenoughupdates.moulconfig.annotations.ConfigLink
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption
import io.github.notenoughupdates.moulconfig.observer.Property

class DropsStatisticsConfig {
    @Expose
    @ConfigOption(
        name = "Enabled",
        desc = "Tally statistics about visitors and the rewards you have received from them."
    )
    @ConfigEditorBoolean
    @FeatureToggle
    val enabled: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Text Format", desc = "Drag text to change the appearance of the overlay.")
    @ConfigEditorDraggableList
    val textFormat: Property<MutableList<DropsStatisticsTextEntry>> = Property.of(
        mutableListOf(
            DropsStatisticsTextEntry.TITLE,
            DropsStatisticsTextEntry.TOTAL_VISITORS,
            DropsStatisticsTextEntry.VISITORS_BY_RARITY,
            DropsStatisticsTextEntry.ACCEPTED,
            DropsStatisticsTextEntry.DENIED,
            DropsStatisticsTextEntry.SPACER_1,
            DropsStatisticsTextEntry.COPPER,
            DropsStatisticsTextEntry.FARMING_EXP,
            DropsStatisticsTextEntry.COINS_SPENT,
            DropsStatisticsTextEntry.OVERGROWN_GRASS,
            DropsStatisticsTextEntry.GREEN_BANDANA,
            DropsStatisticsTextEntry.DEDICATION_IV,
            DropsStatisticsTextEntry.COPPER_DYE,
            DropsStatisticsTextEntry.HYPERCHARGE_CHIP,
            DropsStatisticsTextEntry.QUICKDRAW_CHIP,
            DropsStatisticsTextEntry.FARMING_EXP_BOOST_EPIC,
            DropsStatisticsTextEntry.UNFULFILLED_JERRYSEED,
            DropsStatisticsTextEntry.VOTER_BADGE,
            DropsStatisticsTextEntry.VOTER_BADGE_VIP,
            DropsStatisticsTextEntry.VOTER_BADGE_ELITE,
            DropsStatisticsTextEntry.VOTER_BADGE_SUPREME,
            DropsStatisticsTextEntry.VISITORS_GRATITUDE,
            DropsStatisticsTextEntry.FARMING_CONTEST_DISPLAY,
            DropsStatisticsTextEntry.ASTRONAUT_PERSONALITY,
            DropsStatisticsTextEntry.FAST_FOOD_BARN_SKIN,
            DropsStatisticsTextEntry.JELLY_GREENHOUSE_SKIN,

        )
    )

    /**
     * Generic non VisitorReward stuff belongs in front of the first VisitorReward.
     */
    enum class DropsStatisticsTextEntry(private val displayName: String) {
        // generic stuff
        TITLE("§e§lVisitor Statistics"),
        TOTAL_VISITORS("§e1,636 Total"),
        VISITORS_BY_RARITY("§a1,172§f-§9382§f-§681§f-§d2§f-§c1"),
        ACCEPTED("§21,382 Accepted"),
        DENIED("§c254 Denied"),
        SPACER_1(" "),
        // TODO Rename to Brass
        COPPER("§c62,072 Brass"),
        FARMING_EXP("§33.2m Farming EXP"),
        COINS_SPENT("§647.2m Coins Spent"),
        SPACER_2(" "),
        GARDEN_EXP("§212,600 Garden EXP"),
        BITS("§b4.2k Bits"),
        MITHRIL_POWDER("§220k Mithril Powder"),
        GEMSTONE_POWDER("§d18k Gemstone Powder"),

        // VisitorReward items
        // Todo: Make these names actually in sync with the VisitorReward enum entries
        FLOWERING_BOUQUET("§b23 §9Flowering Bouquet"),
        OVERGROWN_GRASS("§b4 §9Overgrown Grass"),
        GREEN_BANDANA("§b2 §5Green Bandana"),
        DEDICATION_IV("§b1 §9Dedication IV"),
        MUSIC_RUNE_I("§b6 §b◆ Music Rune I"),
        SPACE_HELMET("§b1 §cSpace Helmet"),
        CULTIVATING_I("§b1 §9Cultivating I"),
        REPLENISH_I("§b1 §9Replenish I"),
        DELICATE("§b1 §9Delicate V"),
        // TODO Rename to Brass Dye
        COPPER_DYE("§b1 §8Brass Dye"),
        JUNGLE_KEY("§b1 §5Jungle Key"),
        FRUIT_BOWL("§b1 §9Fruit Bowl"),
        HARVEST_HARBINGER("§b1 §9Harvest Harbinger V"),
        HYPERCHARGE_CHIP("§b3 §9Hypercharge Chip"),
        QUICKDRAW_CHIP("§b7 §9Quickdraw Chip"),
        FARMING_EXP_BOOST_EPIC("§b2 §5Farming Exp Boost"),
        UNFULFILLED_JERRYSEED("§b3 §aUnfulfilled Jerryseed"),
        VOTER_BADGE("§b1 §fVoter's Badge"),
        VOTER_BADGE_VIP("§b1 §aVIP Voter's Badge"),
        VOTER_BADGE_ELITE("§b1 §9Elite Voter's Badge"),
        VOTER_BADGE_SUPREME("§b1 §5Supreme Voter's Badge"),
        DYE_WILD_STRAWBERRY("§b2 §dWild Strawberry Dye"),
        VELVET_TOP_HAT("§b5 §9Velvet Top Hat"),
        CASHMERE_JACKET("§b6 §9Cashmere Jacket"),
        SATIN_TROUSERS("§b4 §9Satin Trousers"),
        OXFORD_SHOES("§b7 §9Oxford Shoes"),
        VISITORS_GRATITUDE("§b7 §fVisitors' Gratitude"),
        FARMING_CONTEST_DISPLAY("§b3 §aFarming Contest Display"),
        ASTRONAUT_PERSONALITY("§b1 §fAstronaut Minion Skin"),
        FAST_FOOD_BARN_SKIN("§b2 §6Fast Food Barn Skin"),
        JELLY_GREENHOUSE_SKIN("§b2 §6Jelly Garden Greenhouse Skin"),
        ;

        override fun toString() = displayName
    }

    @Expose
    @ConfigOption(
        name = "Display Numbers First",
        desc = "Whether the number or drop name displays first.\n" +
            "§eNote: Will not update the preview above!"
    )
    @ConfigEditorBoolean
    val displayNumbersFirst: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigOption(
        name = "Display Icons",
        desc = "Replace the drop names with icons.\n" +
            "§eNote: Will not update the preview above!"
    )
    @ConfigEditorBoolean
    val displayIcons: Property<Boolean> = Property.of(false)

    @Expose
    @ConfigOption(name = "Only on Barn Plot", desc = "Only show the overlay while on the Barn plot.")
    @ConfigEditorBoolean
    val onlyOnBarn: Property<Boolean> = Property.of(true)

    @Expose
    @ConfigLink(owner = DropsStatisticsConfig::class, field = "enabled")
    val pos: Position = Position(5, 20)
}
