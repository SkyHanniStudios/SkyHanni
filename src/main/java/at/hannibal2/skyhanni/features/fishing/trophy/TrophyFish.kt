package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.TrophyFishJson
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings

@KSerializable
enum class TrophyFish(
    val displayName: String,
    val rarity: LorenzRarity,
    internalNameBaseOverride: String? = null,
    private vararg val oldNames: String,
) {
    BLOBFISH("Blobfish", COMMON),
    GUSHER("Gusher", COMMON),
    OBFUSCATED_1("Obfuscated-1", COMMON, oldNames = arrayOf("obfuscatedfish1")),
    STEAMING_HOT_FLOUNDER("Steaming-Hot Flounder", COMMON),
    SULPHUR_SKITTER("Sulphur Skitter", COMMON),

    FLYFISH("Flyfish", UNCOMMON),
    OBFUSCATED_2("Obfuscated-2", UNCOMMON, oldNames = arrayOf("obfuscatedfish2")),
    SLUGFISH("Slugfish", UNCOMMON),

    LAVAHORSE("Lavahorse", RARE),
    MANA_RAY("Mana Ray", RARE),
    OBFUSCATED_3("Obfuscated-3", RARE, oldNames = arrayOf("obfuscatedfish3")),
    VANILLE("Vanille", RARE),
    VOLCANIC_STONEFISH("Volcanic Stonefish", RARE),

    KARATE_FISH("Karate-Fish", EPIC),
    MOLDFIN("Moldfin", EPIC),
    SKELETON_FISH("Skeleton Fish", EPIC),
    SOUL_FISH("Soul Fish", EPIC),

    GOLDEN_FISH("Golden Fish", LEGENDARY),
    ;

    private val internalNameBase by lazy {
        internalNameBaseOverride ?: this.name
    }

    val internalNames: Map<NeuInternalName, TrophyRarity> by lazy {
        TrophyRarity.entries.associateBy { "${internalNameBase}_${it.name}".toInternalName() }
    }

    private val _fillets: MutableMap<TrophyRarity, Int> = enumMapOf()
    val fillets get() = _fillets.toMap()

    var description: String? = null
        private set
    var rate: Int? = null
        private set

    @SkyHanniModule
    companion object {
        private val repoReloadSettings = CoroutineSettings("Trophy fish data reload")

        @Deprecated("Use getByDisplayNameOrNull", ReplaceWith("getByDisplayNameOrNull"))
        internal fun getByCustomDisplayNameOrNull(customDisplayName: String): TrophyFish? = customDisplayName.removeColor().let { colorless ->
            entries.firstOrNull {
                it.displayName == colorless || it.oldNames.contains(colorless)
            }
        }

        fun getByDisplayNameOrNull(displayName: String): TrophyFish? = entries.firstOrNull {
            it.displayName == displayName.removeColor()
        }

        fun getByInternalNameOrNull(internalName: NeuInternalName): TrophyFish? = entries.firstOrNull {
            it.internalNames.containsKey(internalName)
        }

        fun getRarityPairOrNull(internalName: NeuInternalName): Pair<TrophyFish, TrophyRarity>? = entries.firstNotNullOfOrNull {
            if (!it.internalNames.containsKey(internalName)) return@firstNotNullOfOrNull null
            val resolvedRarity = it.internalNames[internalName] ?: return@firstNotNullOfOrNull null
            it to resolvedRarity
        }

        @HandleEvent
        fun onRepoReload(event: RepositoryReloadEvent) = repoReloadSettings.launch {
            event.getConstantAsync<TrophyFishJson>("TrophyFish").trophyFish.forEach { (nameString, info) ->
                getByDisplayNameOrNull(nameString)?.let {
                    it.description = info.description
                    it.rate = info.rate
                    info.fillet.forEach { (trophyRarity, filletCount) ->
                        it._fillets[trophyRarity] = filletCount
                    }
                }
            }
        }
    }
}
