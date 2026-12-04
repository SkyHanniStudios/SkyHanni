package at.hannibal2.skyhanni.features.fishing.trophy

import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.TrophyFishJson
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.skyhannimodule.VirtualEnum
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.LorenzRarity
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.json.SkyHanniAdaptable

@VirtualEnum
@KSerializable
enum class TrophyFish(
    val displayName: String,
    val rarity: LorenzRarity,
) : SkyHanniAdaptable<TrophyFish> {
    BLOBFISH("Blobfish", COMMON),
    GUSHER("Gusher", COMMON),
    OBFUSCATED_FISH_1("Obfuscated-1", COMMON),
    STEAMING_HOT_FLOUNDER("Steaming-Hot Flounder", COMMON),
    SULPHUR_SKITTER("Sulphur Skitter", COMMON),

    FLYFISH("Flyfish", UNCOMMON),
    OBFUSCATED_FISH_2("Obfuscated-2", UNCOMMON),
    SLUGFISH("Slugfish", UNCOMMON),

    LAVA_HORSE("Lavahorse", RARE),
    MANA_RAY("Mana Ray", RARE),
    OBFUSCATED_FISH_3("Obfuscated-3", RARE),
    VANILLE("Vanille", RARE),
    VOLCANIC_STONEFISH("Volcanic Stonefish", RARE),

    KARATE_FISH("Karate Fish", EPIC),
    MOLDFIN("Moldfin", EPIC),
    SKELETON_FISH("Skeleton Fish", EPIC),
    SOUL_FISH("Soul Fish", EPIC),

    GOLDEN_FISH("Golden Fish", LEGENDARY),
    ;

    val coloredName: String by lazy { "${rarity.chatColorCode}$displayName" }
    val internalNames: Map<TrophyRarity, NeuInternalName> by lazy {
        TrophyRarity.entries.associateWith { "${name}_${it.name}".toInternalName() }
    }

    override fun toJsonString(): String = name

    private val fillets: MutableMap<TrophyRarity, Int> = enumMapOf()
    var description: String? = null
        private set
    var rate: Int? = null
        private set

    fun getFilletPer(trophyRarity: TrophyRarity) = fillets[trophyRarity] ?: 0

    @SkyHanniModule
    companion object : SkyHanniAdaptable.Factory<TrophyFish> {
        private val repoReloadSettings = CoroutineSettings("Trophy fish data reload")

        override fun fromJsonString(json: String) = entries.firstOrNull { it.name == json } ?: ErrorManager.skyHanniError(
            "unknown trophy fish json '$json'",
        )

        fun getByInternalNameOrNull(internalName: NeuInternalName): Pair<TrophyFish, TrophyRarity>? = entries.firstOrNull { fish ->
            fish.internalNames.containsValue(internalName)
        }?.let { fish ->
            val rarityString = internalName.asString().split("_").last()
            val resolvedRarity = TrophyRarity.getByName(rarityString) ?: return@let null
            fish to resolvedRarity
        }

        fun getByDisplayNameOrNull(displayName: String): TrophyFish? = displayName.lowercase().let { testName ->
            entries.firstOrNull {
                it.displayName.lowercase() == testName ||
                    // This supports the 'old' custom names (lavahorse, steaminghotflounder, etc.)
                    it.name.lowercase().replace("_", "") == testName
            }
        }

        @HandleEvent
        private fun onRepoReload(event: RepositoryReloadEvent) = repoReloadSettings.launch {
            event.getConstantAsync<TrophyFishJson>("TrophyFish").trophyFish.forEach { (nameString, info) ->
                getByDisplayNameOrNull(nameString)?.apply {
                    description = info.description
                    rate = info.rate
                    fillets.putAll(info.fillet)
                }
            }
            // Called from here so we are sure to have the data
            TrophyFishManager.loadMissingTrophyFish()
            TrophyFishDisplay.update()
        }
    }
}
