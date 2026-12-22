package at.hannibal2.skyhanni.features.fishing

import at.hannibal2.skyhanni.api.SkillApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemsJson
import at.hannibal2.skyhanni.events.ItemInHandChangeEvent
import at.hannibal2.skyhanni.events.OwnInventoryMenuUpdateEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.fishing.BaitUpdateEvent
import at.hannibal2.skyhanni.events.fishing.FishingBobberCastEvent
import at.hannibal2.skyhanni.events.fishing.FishingBobberInLiquidEvent
import at.hannibal2.skyhanni.events.fishing.FishingCatchEvent
import at.hannibal2.skyhanni.features.dungeon.DungeonApi
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishManager
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyFishManager.getFilletValue
import at.hannibal2.skyhanni.features.fishing.trophy.TrophyRarity
import at.hannibal2.skyhanni.features.skillprogress.SkillType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemCategory
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getItemCategoryOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalNames
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RecalculatingValue
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getExtraAttributes
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.addLavas
import at.hannibal2.skyhanni.utils.compat.deceased
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.compat.getCompoundOrDefault
import at.hannibal2.skyhanni.utils.compat.getStringOrDefault
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.projectile.FishingHook
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object FishingApi {

    enum class RodPart {
        HOOK,
        LINE,
        SINKER,
        ;

        val tagName get() = name.lowercase()
    }

    data class BaitType(val displayName: String, val internalName: NeuInternalName) {
        override fun toString(): String {
            return internalName.asString()
        }
    }

    /**
     * REGEX-TEST: BRONZE_HUNTER_HELMET
     * REGEX-TEST: SILVER_HUNTER_CHESTPLATE
     * REGEX-TEST: GOLD_HUNTER_LEGGINGS
     * REGEX-TEST: DIAMOND_HUNTER_BOOTS
     */
    private val trophyArmorNames by RepoPattern.pattern(
        "fishing.trophyfishing.armor",
        "(?<tier>BRONZE|SILVER|GOLD|DIAMOND)_HUNTER_(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS)",
    )

    /**
     * REGEX-TEST: EMBER_HELMET
     * REGEX-TEST: EMBER_CHESTPLATE
     * REGEX-TEST: EMBER_LEGGINGS
     * REGEX-TEST: EMBER_BOOTS
     */
    private val emberArmorNames by RepoPattern.pattern(
        "fishing.trophyfishing.emberarmor",
        "EMBER_(?:HELMET|CHESTPLATE|LEGGINGS|BOOTS)",
    )

    /**
     * REGEX-TEST: Bait Remaining: 49
     */
    private val baitRemainingPattern by RepoPattern.pattern(
        "fishing.bait.inventory",
        "Bait Remaining: (?<amount>[\\d,]+)",
    )

    private val obfuscatedBaits = setOf(
        "OBFUSCATED_FISH_1_BRONZE",
        "OBFUSCATED_FISH_1_SILVER",
        "OBFUSCATED_FISH_1_GOLD",
        "OBFUSCATED_FISH_1_DIAMOND",
        "OBFUSCATED_FISH_2_BRONZE",
        "OBFUSCATED_FISH_2_SILVER",
        "OBFUSCATED_FISH_2_GOLD",
        "OBFUSCATED_FISH_2_DIAMOND",
    ).toInternalNames()

    const val BABY_SLUG_NAME = "Baby Magma Slug"
    private const val BAIT_HOTBAR_INDEX = 8

    private val TREASURE_HOOK = "TREASURE_HOOK".toInternalName()
    private val TROPHY_LINE = "TROPHY_LINE".toInternalName()
    private val HOT_BAIT = "HOT_BAIT".toInternalName()
    private val frostyNpcLocation = LorenzVec(-1.5, 76.0, 92.5)

    val lavaBlocks = buildList { addLavas() }

    private var lavaRods = emptyList<NeuInternalName>()
    private var waterRods = emptyList<NeuInternalName>()

    private var lastPlingSound = SimpleTimeMark.farPast()
    private var lastCatchSound = SimpleTimeMark.farPast()
    private var lastReelTime = SimpleTimeMark.farPast()
    private var lastFishingCatchEvent = SimpleTimeMark.farPast()

    var holdingLavaRod = false
        private set
    private var holdingWaterRod = false
    val holdingRod get() = holdingLavaRod || holdingWaterRod
    var hasTreasureHook = false
        private set
    private var hasTrophyLine = false

    var bobber: FishingHook? = null
        private set
    private var bobberHasTouchedLiquid = false

    private var currentBait: BaitType? = null
    private var currentBaitAmount = 0

    val wearingTrophyArmor by RecalculatingValue(1.seconds) {
        InventoryUtils.getArmor()
            .mapNotNull { stack ->
                val internalName = stack?.getInternalName()?.asString() ?: return@mapNotNull null
                trophyArmorNames.matchMatcher(internalName) { group("tier") }
            }
            .groupingBy { it }
            .eachCount()
            .any { [_, count] -> count >= 2 }
    }

    private val wearingEmberArmor by RecalculatingValue(1.seconds) {
        InventoryUtils.getArmor().all { emberArmorNames.matches(it?.getInternalName()?.asString()) }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<FishingHook>) {
        if (event.entity.playerOwner?.isLocalPlayer != true) return

        bobber = event.entity
        bobberHasTouchedLiquid = false
        FishingBobberCastEvent(event.entity).post()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<FishingHook>) {
        if (event.entity.playerOwner?.isLocalPlayer != true) return

        if (isFishing(true)) {
            lastReelTime = SimpleTimeMark.now()
            attemptFireCatch()
        }

        // Reeling and recasting in the same tick can add the new bobber before the old one leaves
        if (event.entity.uuid == bobber?.uuid)
            resetBobber()
    }

    private fun attemptFireCatch() {
        // If we've had an experience pickup preceded by note block pling,
        // the most recent non-sc catch was > 0.5 seconds ago, and the most recent sc catch was
        // > 0.5 seconds ago, we have a catch!
        val fishingCatch =
            lastReelTime.passedSince() < 0.5.seconds &&
                lastCatchSound.passedSince() < 0.5.seconds &&
                lastFishingCatchEvent.passedSince() > 0.5.seconds &&
                SeaCreatureDetectionApi.lastSeaCreatureFished.passedSince() > 0.5.seconds
        if (!fishingCatch) return

        lastReelTime = SimpleTimeMark.farPast()
        lastFishingCatchEvent = SimpleTimeMark.now()
        FishingCatchEvent.post()
    }

    private fun resetBobber() {
        bobber = null
        bobberHasTouchedLiquid = false
    }

    @HandleEvent
    private fun onWorldChange() = resetBobber()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        if (bobberHasTouchedLiquid) return
        val bobber = bobber?.takeUnless { it.deceased } ?: return
        val isWater = when {
            bobber.isInLava && holdingLavaRod -> false
            bobber.isInWater && holdingWaterRod -> true
            else -> return
        }

        bobberHasTouchedLiquid = true
        FishingBobberInLiquidEvent(bobber, isWater).post()
    }

    @HandleEvent
    private fun onProfileJoin() = updateBaitFromInventory()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onOwnInventoryMenuUpdate(event: OwnInventoryMenuUpdateEvent) = updateBait(event.itemStack)

    private fun updateBaitFromInventory() {
        if (hasGuiOpen()) return
        updateBait(InventoryUtils.getItemsInOwnInventoryWithNull()?.getOrNull(BAIT_HOTBAR_INDEX))
    }

    private fun updateBait(stack: SafeItemStack?) {
        val bait = stack?.takeIf { it.isBait() } ?: return postEmptyBaitUpdate()
        val amount = bait.getLoreComponent().firstNotNullOfOrNull { line ->
            baitRemainingPattern.matchMatcher(line.formattedTextCompatLessResets().removeColor()) { group("amount").formatInt() }
        } ?: return

        postBaitUpdate(BaitType(bait.hoverName.formattedTextCompatLessResets(), bait.getInternalName()), amount, bait)
    }

    private fun postBaitUpdate(baitType: BaitType?, amount: Int, itemStack: SafeItemStack) {
        if (currentBait?.internalName == baitType?.internalName && currentBaitAmount == amount) return
        currentBait = baitType
        currentBaitAmount = amount
        BaitUpdateEvent(baitType, amount, itemStack).post()
    }

    private fun postEmptyBaitUpdate() = postBaitUpdate(null, 0, SafeItemStack.EMPTY)

    private fun hasGuiOpen() = MinecraftCompat.screen.let {
        (it is AbstractContainerScreen<*> || it is AbstractSignEditScreen) && it !is InventoryScreen
    }

    /* Order for sounds for non-sea creature catches:
     * 1. Note block pling (1F pitch and volume)
     * 2. entity orb pickup (0.1F pitch, volume is random)
    */
    @HandleEvent(onlyOnSkyblock = true)
    private fun onPlaySound(event: PlaySoundEvent) {
        if (event.soundName == "block.note_block.pling" && event.pitch == 1F && event.volume == 1F && event.distanceToPlayer < 1.0) {
            lastPlingSound = SimpleTimeMark.now()
        }

        if (
            lastPlingSound.passedSince() < 1.5.seconds &&
            event.soundName == "entity.experience_orb.pickup" &&
            event.volume == .1F &&
            event.distanceToPlayer < 1.0
        ) {
            lastCatchSound = SimpleTimeMark.now()
            attemptFireCatch()
        }
    }

    fun SafeItemStack.isFishingRod() = getInternalName().isFishingRod()
    fun NeuInternalName.isFishingRod() = isLavaRod() || isWaterRod()

    fun NeuInternalName.isLavaRod() = this in lavaRods

    private fun NeuInternalName.isWaterRod() = this in waterRods

    fun SafeItemStack.getFishingRodPart(part: RodPart): NeuInternalName? =
        getExtraAttributes()?.getCompoundOrDefault(part.tagName)?.getStringOrDefault("part")
            ?.takeIf { it.isNotEmpty() }?.toInternalName()

    fun SafeItemStack.isBait(): Boolean {
        val category = getItemCategoryOrNull() ?: return false
        if (category == ItemCategory.BAIT) return true
        val internalName = getInternalNameOrNull() ?: return false
        return internalName in obfuscatedBaits
    }

    @HandleEvent
    private fun onItemInHandChange(event: ItemInHandChangeEvent) {
        val wasHoldingRod = holdingRod
        //  I have no idea what this TODO means. -Dae
        // TODO correct rod type per island water/lava
        holdingLavaRod = event.newItem.isLavaRod()
        holdingWaterRod = event.newItem.isWaterRod()

        if (holdingRod) {
            // If the player is not holding a rod, we want to just save the last state
            hasTreasureHook = event.newStack.getFishingRodPart(RodPart.HOOK) == TREASURE_HOOK
            hasTrophyLine = event.newStack.getFishingRodPart(RodPart.LINE) == TROPHY_LINE

            // Check bait when switching to a fishing rod
            updateBaitFromInventory()
        } else if (wasHoldingRod) {
            postEmptyBaitUpdate()
        }
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        (val lavaFishingRods, val waterFishingRods) = event.getConstant<ItemsJson>("Items")
        lavaRods = lavaFishingRods
        waterRods = waterFishingRods
    }

    fun getFilletPerTrophy(internalName: NeuInternalName): Int {
        val internal = internalName.asString()
        val info = TrophyFishManager.getInfo(internal.substringBeforeLast("_").replace("_", "").lowercase())
        val rarity = TrophyRarity.getByName(internal.substringAfterLast("_")) ?: TrophyRarity.BRONZE
        return info?.getFilletValue(rarity) ?: 0
    }

    fun isFishing(checkRodInHand: Boolean = true) =
        (IsFishingDetection.isFishing || (checkRodInHand && holdingRod)) && !DungeonApi.inDungeon()

    fun seaCreatureCount(entity: ArmorStand): Int {
        if (countIsZero(entity)) return 0

        // TODO repoify this please
        return when (entity.name.string) {
            "Sea Emperor", "Rider of the Deep" -> 2

            else -> 1
        }
    }

    private fun countIsZero(entity: ArmorStand): Boolean {
        val name = entity.name.formattedTextCompatLessResets()
        // a dragon, will always be fought
        if (name == "Reindrake") return true

        // a npc shop
        if (name == "§5Frosty the Snow Blaster") return true

        if (name == "Frosty" && entity.getLorenzVec().distance(frostyNpcLocation) < 1) return true

        val isSummonedSoul = name.contains("'")
        val hasFishingMobName = SeaCreatureManager.allFishingMobs.keys.any { name.contains(it) }
        return !hasFishingMobName || isSummonedSoul
    }

    fun isTrophyFishing(): Boolean {
        if (hasTreasureHook) return false

        if (wearingTrophyArmor ||
            wearingEmberArmor ||
            currentBait?.internalName == HOT_BAIT ||
            hasTrophyLine
        ) {
            return true
        }

        if (!holdingRod) return false

        // TODO: repofiy the levels numbers/islands
        // TODO: Check if hotspot fishing since those have lower level requirements
        val fishingLevel = SkillApi.storage?.get(SkillType.FISHING)?.level
        return when {
            fishingLevel == null -> false
            IslandType.CRIMSON_ISLE.isInIsland() -> fishingLevel < 27
            IslandType.LOTUS_ATOLL.isInIsland() -> fishingLevel < 10
            else -> false
        }
    }
}
