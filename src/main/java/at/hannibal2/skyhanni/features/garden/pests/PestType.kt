package at.hannibal2.skyhanni.features.garden.pests

import at.hannibal2.skyhanni.features.combat.damageindicator.BossType
import at.hannibal2.skyhanni.features.garden.CropType
import at.hannibal2.skyhanni.features.garden.pests.stereo.VinylType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName

enum class PestType(
    val displayName: String,
    val damageIndicatorBoss: BossType,
    val spray: SprayType?,
    val vinyl: VinylType?,
    val internalName: NeuInternalName,
    val crop: CropType?,
    val attributeShard: NeuInternalName?,
    val pluralName: String? = "${displayName}s",
    val eliteLbName: String = displayName.lowercase(),
) {
    BEETLE(
        "Beetle",
        BossType.GARDEN_PEST_BEETLE,
        SprayType.DUNG,
        VinylType.NOT_JUST_A_PEST,
        "BEETLE_CREATURE".toInternalName(),
        CropType.NETHER_WART,
        "ATTRIBUTE_SHARD_CROP_BUG;1".toInternalName(),
    ),
    CRICKET(
        "Cricket",
        BossType.GARDEN_PEST_CRICKET,
        SprayType.HONEY_JAR,
        VinylType.CRICKET_CHOIR,
        "CRICKET_CREATURE".toInternalName(),
        CropType.CARROT,
        "ATTRIBUTE_SHARD_PEST_FORTUNE;1".toInternalName(),
    ),
    EARTHWORM(
        "Earthworm",
        BossType.GARDEN_PEST_EARTHWORM,
        SprayType.COMPOST,
        VinylType.EARTHWORM_ENSEMBLE,
        "EARTHWORM_CREATURE".toInternalName(),
        CropType.MELON,
        "ATTRIBUTE_SHARD_INFILTRATION;1".toInternalName(),
    ),
    FIELD_MOUSE(
        "Field Mouse",
        BossType.GARDEN_PEST_FIELD_MOUSE,
        spray = null,
        vinyl = null,
        "FIELD_MOUSE_CREATURE".toInternalName(),
        crop = null,
        "ATTRIBUTE_SHARD_PEST_LUCK;1".toInternalName(),
        pluralName = "Field Mice",
        eliteLbName = "mouse",
    ),
    FLY(
        "Fly",
        BossType.GARDEN_PEST_FLY,
        SprayType.DUNG,
        VinylType.PRETTY_FLY,
        "FLY_CREATURE".toInternalName(),
        CropType.WHEAT,
        "ATTRIBUTE_SHARD_FORTUNATE_FARMER;1".toInternalName(),
        pluralName = "Flies",
    ),
    LOCUST(
        "Locust",
        BossType.GARDEN_PEST_LOCUST,
        SprayType.PLANT_MATTER,
        VinylType.CICADA_SYMPHONY,
        "LOCUST_CREATURE".toInternalName(),
        CropType.POTATO,
        "ATTRIBUTE_SHARD_CROP_SPEED;1".toInternalName(),
    ),
    LUNAR_MOTH(
        "Lunar Moth",
        BossType.GARDEN_PEST_LUNAR_MOTH,
        SprayType.MOONDEW,
        vinyl = null,
        "LUNAR_MOTH_CREATURE".toInternalName(),
        crop = null, // Always drops Sunflower, Moonflower, *and* Wild Rose
        "ATTRIBUTE_SHARD_LUNAR_POWER;1".toInternalName(),
        eliteLbName = "lunar-moth",
    ),
    MITE(
        "Mite",
        BossType.GARDEN_PEST_MITE,
        SprayType.TASTY_CHEESE,
        VinylType.DYNAMITES,
        "MITE_CREATURE".toInternalName(),
        CropType.CACTUS,
        "ATTRIBUTE_SHARD_FILTER_UPGRADE;1".toInternalName(),
    ),
    MOSQUITO(
        "Mosquito",
        BossType.GARDEN_PEST_MOSQUITO,
        SprayType.COMPOST,
        VinylType.BUZZIN_BEATS,
        "MOSQUITO_CREATURE".toInternalName(),
        CropType.SUGAR_CANE,
        "ATTRIBUTE_SHARD_ENCHANTED_FARMER;1".toInternalName(),
        pluralName = "Mosquitoes",
    ),
    MOTH(
        "Moth",
        BossType.GARDEN_PEST_MOTH,
        SprayType.HONEY_JAR,
        VinylType.WINGS_OF_HARMONY,
        "MOTH_CREATURE".toInternalName(),
        CropType.COCOA_BEANS,
        "ATTRIBUTE_SHARD_PEST_COOLDOWN;1".toInternalName(),
    ),
    RAT(
        "Rat",
        BossType.GARDEN_PEST_RAT,
        SprayType.TASTY_CHEESE,
        VinylType.RODENT_REVOLUTION,
        "RAT_CREATURE".toInternalName(),
        CropType.PUMPKIN,
        "ATTRIBUTE_SHARD_SPRAYONATOR_SERENDIPITY;1".toInternalName(),
    ),
    SLUG(
        "Slug",
        BossType.GARDEN_PEST_SLUG,
        SprayType.PLANT_MATTER,
        VinylType.SLOW_AND_GROOVY,
        "SLUG_CREATURE".toInternalName(),
        CropType.MUSHROOM,
        "ATTRIBUTE_SHARD_BONUS_PEST_CHANCE;1".toInternalName(),
    ),
    PRAYING_MANTIS(
        "Praying Mantis",
        BossType.GARDEN_PEST_PRAYING_MANTIS,
        SprayType.JELLY,
        VinylType.PRAY_FOR_ME,
        "PRAYING_MANTIS_CREATURE".toInternalName(),
        CropType.WILD_ROSE,
        "ATTRIBUTE_SHARD_INSECT_POWER;1".toInternalName(),
        pluralName = "Praying Mantises",
        eliteLbName = "mantis",
    ),
    FIREFLY(
        "Firefly",
        BossType.GARDEN_PEST_FIREFLY,
        SprayType.JELLY,
        VinylType.FIREFLY_IN_THE_HOLE,
        "FIREFLY_CREATURE".toInternalName(),
        CropType.MOONFLOWER,
        "ATTRIBUTE_SHARD_SOLAR_POWER;1".toInternalName(),
    ),
    DRAGONFLY(
        "Dragonfly",
        BossType.GARDEN_PEST_DRAGONFLY,
        SprayType.JELLY,
        VinylType.IMAGINE_DRAGONFLIES,
        "DRAGONFLY_CREATURE".toInternalName(),
        CropType.SUNFLOWER,
        "ATTRIBUTE_SHARD_GARDEN_WISDOM;1".toInternalName(),
    ),

    // TODO replace with null
    // For use in the Pest Profit Tracker, in cases where an item cannot have an identified PestType
    // Display name intentionally omitted to aid in filtering out this entry.
    UNKNOWN(
        "",
        BossType.DUMMY,
        spray = null,
        vinyl = null,
        "DUMMY".toInternalName(),
        attributeShard = null,
        crop = null,
    ),
    ;

    override fun toString(): String {
        return displayName
    }

    @SkyHanniModule
    companion object {
        val filterableEntries by lazy { entries.filter { it.displayName.isNotEmpty() } }

        fun getByVinylOrNull(vinyl: VinylType): PestType? {
            return filterableEntries.firstOrNull { it.vinyl == vinyl }
        }

        fun getByNameOrNull(name: String): PestType? {
            return filterableEntries.firstOrNull { it.displayName.equals(name, ignoreCase = true) }
        }

        fun getByName(name: String) = getByNameOrNull(name) ?: error("No valid pest type '$name'")

        private val internalNameRareDropMap: Map<NeuInternalName, PestType?> = mapOf(
            // Beetle deterministic drops
            "ENCHANTED_NETHER_STALK" to BEETLE,
            "PESTERMINATOR;1" to BEETLE,
            "VINYL_BEETLE" to BEETLE,
            "MUTANT_NETHER_STALK" to BEETLE,

            // Cricket deterministic drops
            "ENCHANTED_CARROT" to CRICKET,
            "ENCHANTED_GOLDEN_CARROT" to CRICKET,
            "VINYL_CRICKET_CHOIR" to CRICKET,
            "CHIRPING_STEREO" to CRICKET,

            // Earthworm deterministic drops
            "ENCHANTED_MELON" to EARTHWORM,
            "VINYL_EARTHWORM_ENSEMBLE" to EARTHWORM,
            "ENCHANTED_MELON_BLOCK" to EARTHWORM,
            "BOOKWORM_BOOK" to EARTHWORM,

            // Field Mouse deterministic drops
            "SQUEAKY_TOY" to FIELD_MOUSE,
            "SQUEAKY_MOUSEMAT" to FIELD_MOUSE,

            // Fly deterministic drops
            "ENCHANTED_WHEAT" to FLY,
            "BEADY_EYES" to FLY,
            "VINYL_PRETTY_FLY" to FLY,
            "ENCHANTED_HAY_BALE" to FLY,
            // Old Fly drops
            "TIGHTLY_TIED_HAY_BALE" to FLY,
            "ENCHANTED_HAY_BLOCK" to FLY,

            // Locust deterministic drops
            "ENCHANTED_POTATO" to LOCUST,
            "VINYL_CICADA_SYMPHONY" to LOCUST,
            "ENCHANTED_BAKED_POTATO" to LOCUST,
            "LOCUST_LARVA" to LOCUST,
            // Old Locust drops
            "SUNDER;6" to LOCUST,

            // Mite deterministic drops
            "ENCHANTED_CACTUS_GREEN" to MITE,
            "VINYL_DYNAMITES" to MITE,
            "ENCHANTED_CACTUS" to MITE,
            "ATMOSPHERIC_FILTER" to MITE,

            // Mosquito deterministic drops
            "ENCHANTED_SUGAR" to MOSQUITO,
            "VINYL_BUZZIN_BEATS" to MOSQUITO,
            "ENCHANTED_SUGAR_CANE" to MOSQUITO,
            "CLIPPED_WINGS" to MOSQUITO,

            // Moth deterministic drops
            "ENCHANTED_COCOA" to MOTH,
            "VINYL_WINGS_OF_HARMONY" to MOTH,
            "ENCHANTED_COOKIE" to MOTH,
            "WRIGGLING_LARVA" to MOTH,

            // Rat deterministic drops
            "ENCHANTED_PUMPKIN" to RAT,
            "VINYL_RODENT_REVOLUTION" to RAT,
            "POLISHED_PUMPKIN" to RAT,
            "RAT;4" to RAT,

            // Slug deterministic drops
            "ENCHANTED_RED_MUSHROOM" to SLUG,
            "ENCHANTED_BROWN_MUSHROOM" to SLUG,
            "VINYL_SLOW_AND_GROOVY" to SLUG,
            "ENCHANTED_HUGE_MUSHROOM_1" to SLUG,
            "ENCHANTED_HUGE_MUSHROOM_2" to SLUG,
            "SLUG;3" to SLUG,
            "SLUG;4" to SLUG,

            // Dragonfly deterministic drops
            "ENCHANTED_SUNFLOWER" to DRAGONFLY,
            "COMPACTED_SUNFLOWER" to DRAGONFLY,
            "VERMIN_VAPORIZER_GARDEN_CHIP" to DRAGONFLY,
            "VINYL_IMAGINE_DRAGONFLIES" to DRAGONFLY,

            // Praying Mantis deterministic drops
            "ENCHANTED_WILD_ROSE" to PRAYING_MANTIS,
            "COMPACTED_WILD_ROSE" to PRAYING_MANTIS,
            "MANTID_CLAW" to PRAYING_MANTIS,
            "VINYL_PRAY_FOR_ME" to PRAYING_MANTIS,

            // Firefly deterministic drops
            "ENCHANTED_MOONFLOWER" to FIREFLY,
            "COMPACTED_MOONFLOWER" to FIREFLY,
            "FIRE_IN_A_BOTTLE" to FIREFLY,
            "VINYL_FIREFLY" to FIREFLY,

            // Lunar Moth deterministic drops
            "ULTIMATE_SUNSET;1" to LUNAR_MOTH,

            // Spray drops only send chat message from mice
            "COMPOST" to FIELD_MOUSE,
            "HONEY_JAR" to FIELD_MOUSE,
            "DUNG" to FIELD_MOUSE,
            "PLANT_MATTER" to FIELD_MOUSE,
            "CHEESE_FUEL" to FIELD_MOUSE,
            "JELLY" to FIELD_MOUSE,

            // Indeterministic drops
            "DYE_DUNG" to UNKNOWN,
        ).map {
            it.key.toInternalName() to it.value
        }.toMap()

        fun getByItemInternalNameOrNull(internalName: NeuInternalName): PestType? = when {
            internalName.asString().startsWith("ATTRIBUTE_SHARD_") ->
                PestType.entries.firstOrNull { it.attributeShard == internalName }
            else -> internalNameRareDropMap[internalName]
        }
    }
}
