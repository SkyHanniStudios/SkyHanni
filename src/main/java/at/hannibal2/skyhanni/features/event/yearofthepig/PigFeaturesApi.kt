package at.hannibal2.skyhanni.features.event.yearofthepig

import at.hannibal2.skyhanni.api.DevConfigAccess
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityClickEvent
import at.hannibal2.skyhanni.events.yearofthepig.ShinyOrbChargedEvent
import at.hannibal2.skyhanni.events.yearofthepig.ShinyOrbLootedEvent
import at.hannibal2.skyhanni.events.yearofthepig.ShinyOrbUsedEvent
import at.hannibal2.skyhanni.features.skillprogress.SkillType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getEntitiesNearby
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceTo
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.MobUtils.mob
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.formatIntOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.groupOrNull
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.SkyBlockTime
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.animal.pig.Pig
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object PigFeaturesApi {

    class ShinyOrbData(
        val pigEntityId: Int,
        val shinyOrbEntityId: Int,
        val shinyOrbLocation: LorenzVec,
        val spawnTime: SimpleTimeMark = SimpleTimeMark.farPast(),
    )

    private val patternGroup = RepoPattern.group("event.year-of-the-pig")

    private val SHINY_ORB_ITEM = "SHINY_ORB".toInternalName()

    private val data: MutableList<ShinyOrbData> = mutableListOf()
    val dataSetList get(): List<ShinyOrbData> = data

    private fun tryToRemoveOrb() {
        DelayedRun.runDelayed(1.seconds) {
            data.removeIf { dataSet ->
                val pigId = dataSet.pigEntityId
                EntityUtils.getEntityByID(pigId) == null && dataSet.spawnTime.passedSince() > 2.seconds
            }
        }
    }

    // <editor-fold desc="Patterns">
    private val orbChargedChatPattern by patternGroup.pattern(
        "chat.orb.charged.colorless",
        "SHINY! The orb is charged! Click on it for loot!",
    )

    private val orbExpiredChatPattern by patternGroup.pattern(
        "chat.orb.expired.colorless",
        "Your Shiny Orb and associated pig expired and disappeared\\.",
    )

    /**
     * REGEX-TEST: SHINY! You received a Shiny Token and Blood God Crest from the Shiny Pig's orb!
     * REGEX-TEST: SHINY! You received a Shiny Token and +1,185,000 Coins from the Shiny Pig's orb!
     * REGEX-TEST: SHINY! You received a Shiny Token and +1,000 Foraging XP from the Shiny Pig's orb!
     * REGEX-TEST: SHINY! You received a Shiny Token and 16x Enchanted Potato from the Shiny Pig's orb!
     * REGEX-TEST: SHINY! You received a Shiny Token and +5,000 Combat XP from the Shiny Pig's orb!
     * REGEX-TEST: SHINY! You received a Shiny Token, +19,500 Coins, and Harvesting VI from the Shiny Pig's orb!
     */
    private val orbLootedChatPattern by patternGroup.pattern(
        "chat.orb.looted",
        "SHINY! You received a Shiny Token(?: and |, )(?<reward>.+?)(?:, and (?<reward2>.+?))? from the Shiny Pig's orb!",
    )

    /**
     * REGEX-TEST: +3,000 Coins
     * REGEX-TEST: +9,721 Coins
     */
    private val coinsRewardPattern by patternGroup.pattern(
        "orb.reward.coins",
        "\\+(?<amount>[\\d,]+) Coins",
    )

    /**
     * REGEX-TEST: +1,000 Mining XP
     * REGEX-TEST: +1,000 Alchemy XP
     */
    private val skillXpRewardPattern by patternGroup.pattern(
        "orb.reward.skillxp",
        "\\+(?<amount>[\\d,]+) (?<skill>.*) XP",
    )
    // </editor-fold>

    private const val YEAR_OF_THE_PIG_OFFSET = 11

    fun isYearOfThePig(): Boolean {
        val sbYear = SkyBlockTime.now().year
        val yearOffset = sbYear % 12
        return yearOffset == YEAR_OF_THE_PIG_OFFSET || DevConfigAccess.simulation.alwaysYearOfThePig
    }

    @HandleEvent
    private fun onWorldChange() {
        data.clear()
    }

    @HandleEvent(onlyOnIsland = IslandType.HUB)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isYearOfThePig()) return
        val message = event.cleanMessage

        orbChargedChatPattern.matchMatcher(message) {
            val orbEntity = tryFindOrb(LocationUtils.playerLocation())
            ShinyOrbChargedEvent(orbEntity?.id).post()
        }

        orbLootedChatPattern.matchMatcher(message) {
            val rewards = buildList {
                add(group("reward"))
                groupOrNull("reward2")?.let(::add)
                groupOrNull("reward3")?.let(::add)
            }

            handleLootedOrb(rewards)
            tryToRemoveOrb()
        }

        orbExpiredChatPattern.matchMatcher(message) {
            val oldestData = dataSetList.maxByOrNull { it.spawnTime.passedSince() } ?: return@matchMatcher

            val pigId = oldestData.pigEntityId
            val pigEntity = EntityUtils.getEntityByID(pigId)
            if (pigEntity == null) data.removeIf { it.pigEntityId == pigId }
        }
    }

    private val ORB_SKULL by SkullTextureHolder.texture("SHINY_PIG_ORB")

    private fun tryFindOrb(location: LorenzVec): ArmorStand? {
        val nearbyStands = location.getEntitiesNearby<ArmorStand>(5.0).toList()
        val sortedStands = nearbyStands.sortedBy { it.distanceTo(location) }
        return sortedStands.firstOrNull { stand ->
            stand.wearingSkullTexture(ORB_SKULL)
        }
    }

    private fun handleLootedOrb(rewards: List<String>) {
        val parsedRewards = rewards.mapNotNull { reward ->
            coinsRewardPattern.matchMatcher(reward) {
                val amount = group("amount").formatIntOrNull() ?: return@matchMatcher null
                return@mapNotNull ShinyOrbLootedEvent.Reward.Coins(amount)
            }

            skillXpRewardPattern.matchMatcher(reward) {
                val amount = group("amount").formatIntOrNull() ?: return@matchMatcher null
                val skill = SkillType.getByNameOrNull(group("skill")) ?: return@matchMatcher null
                return@mapNotNull ShinyOrbLootedEvent.Reward.SkillXp(skill, amount)
            }

            val (lootName, lootAmount) = ItemUtils.readItemAmount(reward) ?: return@mapNotNull null
            val lootInternalName = NeuInternalName.fromItemNameOrNull(lootName) ?: run {
                ErrorManager.skyHanniError("Could not find internal name for §c\"$lootName§c\"")
            }

            ShinyOrbLootedEvent.Reward.Loot(lootInternalName, lootAmount)
        }

        if (parsedRewards.isNotEmpty()) {
            ShinyOrbLootedEvent(parsedRewards).post()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.HUB)
    private fun onEntityClick(event: EntityClickEvent) {
        if (!isYearOfThePig()) return

        if (InventoryUtils.getItemInHand()?.getInternalNameOrNull() != SHINY_ORB_ITEM) return

        val entity = event.entity
        if (entity is Pig && entity.mob?.name == "SHINY PIG") entity.handlePigClick()
    }

    private fun Pig.handlePigClick() {
        val pigStartingLocation = this.getLorenzVec()
        DelayedRun.runDelayed(1.seconds) {
            if (dataSetList.any { it.pigEntityId == this.id }) return@runDelayed
            val orbEntity = tryFindOrb(pigStartingLocation)
            orbEntity ?: return@runDelayed
            data.add(
                ShinyOrbData(
                    pigEntityId = this.id,
                    shinyOrbEntityId = orbEntity.id,
                    shinyOrbLocation = orbEntity.getLorenzVec() + LorenzVec(0, 2, 0),
                    spawnTime = SimpleTimeMark.now(),
                ),
            )
            ShinyOrbUsedEvent().post()
        }
    }
}
