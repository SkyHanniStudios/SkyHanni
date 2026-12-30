package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.config.ConfigManager
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.features.fishing.FishingApi.getFishingRodPart
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.CachedItemData.Companion.cachedData
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.containsCompound
import at.hannibal2.skyhanni.utils.ItemUtils.extraAttributes
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.getStringList
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.isPositive
import at.hannibal2.skyhanni.utils.RegexUtils.anyMatches
import at.hannibal2.skyhanni.utils.compat.getBooleanOrDefault
import at.hannibal2.skyhanni.utils.compat.getByteOrDefault
import at.hannibal2.skyhanni.utils.compat.getCompoundOrDefault
import at.hannibal2.skyhanni.utils.compat.getDoubleOrDefault
import at.hannibal2.skyhanni.utils.compat.getIntOrDefault
import at.hannibal2.skyhanni.utils.compat.getLongOrDefault
import at.hannibal2.skyhanni.utils.compat.getStringOrDefault
import com.google.gson.JsonObject
import com.google.gson.annotations.Expose
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Items
import java.util.Locale
import java.util.UUID
import kotlin.jvm.optionals.getOrElse
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Suppress("TooManyFunctions")
object SkyBlockItemModifierUtils {

    fun SafeItemStack.getCoinsOfAvarice() = getAttributeLong("collected_coins")

    private val drillPartTypes = listOf("drill_part_upgrade_module", "drill_part_engine", "drill_part_fuel_tank")

    fun SafeItemStack.getHotPotatoCount() = getAttributeInt("hot_potato_count")

    fun SafeItemStack.getWetBookCount() = getAttributeInt("wet_book_count")

    fun SafeItemStack.getFarmingForDummiesCount() = getAttributeInt("farming_for_dummies_count")

    fun SafeItemStack.getOverclockerCount() = getAttributeInt("levelable_overclocks")

    fun SafeItemStack.getPolarvoidBookCount() = getAttributeInt("polarvoid")

    fun SafeItemStack.getBookwormBookCount() = getAttributeInt("bookworm_books")

    fun SafeItemStack.getCultivatingCounter() = getAttributeLong("farmed_cultivating")

    fun SafeItemStack.getOldHoeCounter() = getAttributeLong("mined_crops")
    fun SafeItemStack.getHoeExp() = getAttributeDouble("levelable_exp")?.toLong()
    fun SafeItemStack.getHoeLevel() = getAttributeInt("levelable_lvl")

    fun SafeItemStack.getSilexCount() = getHypixelEnchantments()?.get("efficiency")?.let {
        it - 5 - getBaseSilexCount()
    }?.takeIf { it > 0 }

    fun SafeItemStack.getMithrilInfusion(): Boolean = getAttributeByte("mithril_infusion") == 1.toByte()
    fun SafeItemStack.getFreeWill(): Boolean = getAttributeByte("free_will") == 1.toByte()

    private fun SafeItemStack.getBaseSilexCount() = when (getInternalName().asString()) {
        "STONK_PICKAXE" -> 1
        "PROMISING_SPADE" -> 5

        else -> 0
    }

    fun SafeItemStack.getTransmissionTunerCount() = getAttributeInt("tuned_transmission")

    fun SafeItemStack.getManaDisintegrators() = getAttributeInt("mana_disintegrator_count")

    fun SafeItemStack.getDungeonStarCount() = if (isDungeonItem()) {
        getStarCount() ?: getAttributeInt("dungeon_item_level")
    } else null

    fun SafeItemStack.getStarCount() = getAttributeInt("upgrade_level")

    fun SafeItemStack.getDungeonItemQuality() = getAttributeInt("baseStatBoostPercentage")

    private fun SafeItemStack.isDungeonItem() = getLore().any { it.contains("DUNGEON ") }

    @KSerializable
    data class PetInfo(
        @Expose val type: String,
        @Expose val active: Boolean = false,
        @Expose val exp: Double = 0.0,
        @Expose val tier: LorenzRarity,
        @Expose val hideInfo: Boolean = false,
        @Expose val heldItem: NeuInternalName? = null,
        @Expose val candyUsed: Int = 0,
        @Expose val skin: String? = null,
        @Expose private val uuid: UUID? = null,
        @Expose private val uniqueId: UUID? = null, // Only null when pet is read from a shop, or another non-"owned" source
        @Expose val hideRightClick: Boolean? = null,
        @Expose val noMove: Boolean? = null,
        @Expose val extraData: JsonObject? = null,
    ) {
        val ownedUuid: UUID? get() = uniqueId ?: uuid
        val properSkinItem get() = skin?.let { "PET_SKIN_$skin".toInternalName() }
        fun getSkinVariantIndex() = extraData?.let { PetUtils.getVariantIndexOrNull(it) }
    }

    fun SafeItemStack.getPetCandyUsed(): Int? {
        val data = cachedData
        if (data.petCandies == -1) {
            data.petCandies = getPetInfo()?.candyUsed
        }
        return data.petCandies
    }

    fun SafeItemStack.getHeldPetItem(): NeuInternalName? {
        val data = cachedData
        if (data.heldItem == NeuInternalName.NONE) {
            data.heldItem = getPetInfo()?.heldItem
        }
        return data.heldItem
    }

    fun SafeItemStack.isRiftTransferable(): Boolean {
        val data = cachedData
        return data.riftTransferable
            ?: UtilsPatterns.riftTransferablePattern.anyMatches(getLore())
                .also { data.riftTransferable = it }
    }

    fun SafeItemStack.isRiftExportable(): Boolean {
        val data = cachedData
        return data.riftExportable
            ?: UtilsPatterns.riftExportablePattern.anyMatches(getLore())
                .also { data.riftExportable = it }
    }

    fun SafeItemStack.wasRiftTransferred(): Boolean = getAttributeBoolean("rift_transferred")

    private val warnedAboutPetParseFailure: MutableSet<String> = mutableSetOf()
    private var lastWarnedParseFailure: SimpleTimeMark = SimpleTimeMark.farPast()

    fun SafeItemStack.getPetInfo(): PetInfo? {
        val colorlessName = cleanName
        // Repo pets will always return null for PetInfo, don't even attempt to parse it
        if (colorlessName.contains("→") || colorlessName.contains("{LVL}")) return null
        val petInfoJson = getExtraAttributes()?.takeIf {
            it.contains("petInfo")
        }?.getStringOrDefault("petInfo")?.takeIf {
            it.isNotEmpty()
        } ?: return null

        return try {
            ConfigManager.gson.fromJson(petInfoJson, PetInfo::class.java)
        } catch (e: Exception) {
            val added = warnedAboutPetParseFailure.add(colorlessName)
            if (!added || lastWarnedParseFailure.passedSince() <= 1.minutes) return null
            lastWarnedParseFailure = SimpleTimeMark.now()
            ErrorManager.logErrorWithData(
                e,
                "Failed to parse pet info for item: $colorlessName",
                "extraAttributes" to extraAttributes.toString(),
                "petInfoJson" to petInfoJson,
            )
            null
        }
    }

    fun SafeItemStack.getPetLevel(): Int = getPetInfo()?.let(PetUtils::xpToLevel) ?: 1

    fun SafeItemStack.getMaxPetLevel(): Int = PetUtils.getMaxLevel(getInternalName())

    fun SafeItemStack.getDrillUpgrades() = getExtraAttributes()?.let {
        val list = mutableListOf<NeuInternalName>()
        for (attributes in it.keySet()) {
            if (attributes in drillPartTypes) {
                val upgradeItem = it.getStringOrDefault(attributes)
                list.add(upgradeItem.uppercase().toInternalName())
            }
        }
        list
    }

    fun SafeItemStack.getRodParts(): List<NeuInternalName> {
        return FishingApi.RodPart.entries.mapNotNull {
            this.getFishingRodPart(it)
        }
    }

    fun SafeItemStack.getPowerScroll() = getAttributeString("power_ability_scroll")?.toInternalName()

    fun SafeItemStack.getEnrichment() = getAttributeString("talisman_enrichment")

    fun SafeItemStack.getHelmetSkin() = getAttributeString("skin")?.toInternalName()

    fun SafeItemStack.getArmorDye() = getAttributeString("dye_item")?.toInternalName()

    fun SafeItemStack.getFungiCutterMode() = getAttributeString("fungi_cutter_mode")

    fun SafeItemStack.getRanchersSpeed() = getAttributeInt("ranchers_speed")

    fun SafeItemStack.getRune(): NeuInternalName? {
        val runesMap = getExtraAttributes()?.getCompoundOrDefault("runes") ?: return null
        val runesList = runesMap.keySet().associateWith { runesMap.getIntOrDefault(it) }.toList()
        if (runesList.isEmpty()) return null
        val [name, tier] = runesList.first()
        return "${name.uppercase()}_RUNE;$tier".toInternalName()
    }

    fun SafeItemStack.getAbilityScrolls() = getExtraAttributes()?.let { compound ->
        val ultimateWitherScroll = "ULTIMATE_WITHER_SCROLL".toInternalName()
        val implosion = "IMPLOSION_SCROLL".toInternalName()
        val witherShield = "WITHER_SHIELD_SCROLL".toInternalName()
        val shadowWarp = "SHADOW_WARP_SCROLL".toInternalName()

        val scrolls = mutableSetOf<NeuInternalName>()

        for (scroll in compound.getStringList("ability_scroll").map { it.toInternalName() }) {
            if (scroll == ultimateWitherScroll) {
                scrolls.add(implosion)
                scrolls.add(witherShield)
                scrolls.add(shadowWarp)
                continue
            }
            scrolls.add(scroll)
        }

        scrolls.toList()
    }

    fun SafeItemStack.getAttributes() = getExtraAttributes()
        ?.takeIf { it.containsCompound("attributes") }
        ?.getCompoundOrDefault("attributes")
        ?.let { attr ->
            attr.keySet().map {
                it.uppercase() to attr.getIntOrDefault(it)
            }.sortedBy { it.first }
        }

    fun SafeItemStack.hasAttributes() = getAttributes() != null

    fun SafeItemStack.getReforgeModifier() = getAttributeString("modifier")

    fun SafeItemStack.isRecombobulated() = getAttributeInt("rarity_upgrades").isPositive()

    fun SafeItemStack.hasJalapenoBook() = getAttributeInt("jalapeno_count").isPositive()

    fun SafeItemStack.hasEtherwarp() = getAttributeBoolean("ethermerge")

    fun SafeItemStack.hasWoodSingularity() = getAttributeInt("wood_singularity_count").isPositive()

    fun SafeItemStack.hasDivanPowderCoating() = getAttributeBoolean("divan_powder_coating")

    fun SafeItemStack.hasArtOfWar() = getAttributeInt("art_of_war_count").isPositive()

    fun SafeItemStack.hasBookOfStats() = getAttributeInt("stats_book") != null

    fun SafeItemStack.hasArtOfPeace() = getAttributeBoolean("artOfPeaceApplied")

    fun SafeItemStack.isMuseumDonated() = getAttributeBoolean("donated_museum")

    fun SafeItemStack.getLivingMetalProgress() = getAttributeInt("lm_evo")

    fun SafeItemStack.getSecondsHeld() = when (getItemId()) { // TODO move item IDs and attribute tags to repo
        "NEW_BOTTLE_OF_JYRRE" -> getAttributeInt("bottle_of_jyrre_seconds")
        "DISCRITE" -> getAttributeInt("rift_discrite_seconds")
        else -> getAttributeInt("seconds_held")
    }

    fun SafeItemStack.getEdition() = getAttributeInt("edition")

    fun SafeItemStack.getNewYearCake() = getAttributeInt("new_years_cake")

    fun SafeItemStack.getPersonalCompactorActive() = getAttributeByte("PERSONAL_DELETOR_ACTIVE") == 1.toByte()

    fun SafeItemStack.getHypixelEnchantments(): Map<String, Int>? = getExtraAttributes()
        ?.takeIf { it.contains("enchantments") }
        ?.run {
            val enchantments = this.getCompoundOrDefault("enchantments")
            enchantments.keySet().associateWith { enchantments.getIntOrDefault(it) }
        }

    fun SafeItemStack.getAppliedPocketSackInASack(): Int? {
        val data = cachedData
        if (data.sackInASack == -1) {
            data.sackInASack = getAttributeInt("sack_pss")
        }
        return data.sackInASack
    }

    fun SafeItemStack.getRecipientName() = getAttributeString("recipient_name")

    fun SafeItemStack.getItemUuid() = getAttributeString("uuid")

    fun SafeItemStack.getItemId() = getAttributeString("id")

    fun SafeItemStack.getMinecraftId() = BuiltInRegistries.ITEM.getKey(itemType)

    // Credit to SkyblockAPI
    fun SafeItemStack.getForagingBoosters(): List<NeuInternalName> {
        val boosters = extraAttributes.getCompoundOrEmpty("booster_tiers").entrySet().associate { (key, value) ->
            key to value.asInt().getOrElse { 0 }
        }
        if (boosters.isEmpty()) return emptyList()

        return buildList {
            for ([type, maxTier] in boosters) {
                for (tier in 1..maxTier) {
                    if (tier == 1 && !type.equals("hunting_wisdom", ignoreCase = true)) {
                        add("${type}_BOOSTER".toInternalName())
                    } else {
                        val rarity = LorenzRarity.fromNeuPetIndex(tier - 1) ?: continue
                        add("${type}_BOOSTER_${rarity.name}".toInternalName())
                    }
                }
            }
        }
    }

    private val identifierPattern = "[a-z0-9_\\-.:]+".toRegex()

    fun isVanillaItem(itemId: String): Boolean {
        if (!identifierPattern.matches(itemId)) return false
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId)) != Items.AIR
    }

    fun SafeItemStack.getGemstones() = getExtraAttributes()?.let {
        val list = mutableListOf<GemstoneSlot>()
        for (attributes in it.keySet()) {
            if (attributes != "gems") continue
            val gemstones = it.getCompoundOrDefault(attributes)
            for (key in gemstones.keySet()) {
                if (key.endsWith("_gem")) continue
                if (key == "unlocked_slots") continue
                var value = gemstones.getStringOrDefault(key)
                if (value == "") {
                    val tag = gemstones.getCompoundOrDefault(key)
                    value = tag.getStringOrDefault("quality")
                    if (value == "") continue
                }

                val rawType = key.split("_")[0]
                val type = GemstoneType.getByNameOrNull(rawType)

                val quality = GemstoneQuality.getByNameOrNull(value)
                if (quality == null) {
                    ChatUtils.debug(
                        ITEMS,
                        "Gemstone quality is null for item name().formattedTextCompatLeadingWhiteLessResets()§7: ('$key' = '$value')",
                    )
                    continue
                }
                if (type != null) {
                    list.add(GemstoneSlot(type, quality))
                } else {
                    val newKey = gemstones.getStringOrDefault(key + "_gem")
                    val newType = GemstoneType.getByNameOrNull(newKey)
                    if (newType == null) {
                        ChatUtils.debug(
                            ITEMS,
                            "Gemstone type is null for item name().formattedTextCompatLeadingWhiteLessResets()§7: " +
                                "('$newKey' with '$key' = '$value')",
                        )
                        continue
                    }
                    list.add(GemstoneSlot(newType, quality))
                }
            }
        }
        list
    }

    fun SafeItemStack.getAttributeString(label: String) =
        getExtraAttributes()?.getStringOrDefault(label)?.takeUnless { it.isBlank() }

    private fun SafeItemStack.getAttributeInt(label: String) =
        getExtraAttributes()?.getIntOrDefault(label)?.takeUnless { it == 0 }

    private fun SafeItemStack.getAttributeLong(label: String) =
        getExtraAttributes()?.getLongOrDefault(label)?.takeUnless { it == 0L }

    private fun SafeItemStack.getAttributeDouble(label: String) =
        getExtraAttributes()?.getDoubleOrDefault(label)?.takeUnless { it == 0.0 }

    private fun SafeItemStack.getAttributeBoolean(label: String) =
        getExtraAttributes()?.getBooleanOrDefault(label) ?: false

    private fun SafeItemStack.getAttributeByte(label: String) =
        getExtraAttributes()?.getByteOrDefault(label) ?: 0

    fun SafeItemStack.getExtraAttributes(): CompoundTag? {
        val data = cachedData
        if (data.lastExtraAttributesFetchTime.passedSince() < 0.1.seconds) {
            return data.lastExtraAttributes
        }
        val extraAttributes = get(DataComponents.CUSTOM_DATA)?.copyTag()
        data.lastExtraAttributes = extraAttributes
        data.lastExtraAttributesFetchTime = SimpleTimeMark.now()
        return extraAttributes
    }

    class GemstoneSlot(private val type: GemstoneType, private val quality: GemstoneQuality) {
        fun getInternalName() = "${quality.name}_${type.name}_GEM".toInternalName()
    }

    enum class GemstoneQuality(private val displayName: String, private val color: LorenzColor) {
        ROUGH("Rough", LorenzColor.WHITE),
        FLAWED("Flawed", LorenzColor.GREEN),
        FINE("Fine", LorenzColor.BLUE),
        FLAWLESS("Flawless", LorenzColor.DARK_PURPLE),
        PERFECT("Perfect", LorenzColor.GOLD),
        ;

        override fun toString() = displayName
        fun toDisplayString() = "${color.getChatColor()}$displayName"

        companion object {

            fun getByNameOrNull(name: String) = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        }
    }

    enum class GemstoneType(val displayName: String, private val color: LorenzColor) {
        JADE("Jade", LorenzColor.GREEN),
        AMBER("Amber", LorenzColor.GOLD),
        TOPAZ("Topaz", LorenzColor.YELLOW),
        SAPPHIRE("Sapphire", LorenzColor.BLUE),
        AMETHYST("Amethyst", LorenzColor.DARK_PURPLE),
        JASPER("Jasper", LorenzColor.LIGHT_PURPLE),
        RUBY("Ruby", LorenzColor.RED),
        OPAL("Opal", LorenzColor.WHITE),
        ONYX("Onyx", LorenzColor.DARK_GRAY),
        AQUAMARINE("Aquamarine", LorenzColor.AQUA),
        CITRINE("Citrine", LorenzColor.DARK_RED),
        PERIDOT("Peridot", LorenzColor.DARK_GREEN),
        ;

        override fun toString() = displayName
        fun toDisplayString() = "${color.getChatColor()}$displayName"

        companion object {

            fun getByNameOrNull(name: String) = entries.firstOrNull { it.name == name || it.displayName == name }
        }
    }

    enum class GemstoneSlotType(val colorCode: Char) {
        JADE('a'),
        AMBER('6'),
        TOPAZ('e'),
        SAPPHIRE('b'),
        AMETHYST('5'),
        JASPER('d'),
        RUBY('c'),
        OPAL('f'),
        ONYX('8'),
        AQUAMARINE('3'),
        CITRINE('4'),
        PERIDOT('2'),
        COMBAT('4'),
        DEFENSIVE('a'),
        MINING('5'),
        UNIVERSAL('f'),
        ;

        companion object {

            fun getByName(name: String): GemstoneSlotType =
                entries.firstOrNull { name.uppercase(Locale.ENGLISH).contains(it.name) }
                    ?: error("Unknown GemstoneSlotType: '$name'")

            fun getColorCode(name: String) = getByName(name).colorCode
        }
    }
}
