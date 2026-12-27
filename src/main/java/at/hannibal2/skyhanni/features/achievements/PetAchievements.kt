package at.hannibal2.skyhanni.features.achievements

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.api.pet.PetStorageApi
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent

@SkyHanniModule
object PetAchievements {

    /**
     * REGEX-TEST: Your Pet Score: 435
     */
    private val petScorePattern by AchievementManager.patternGroup.pattern(
        "pet-score",
        "Your Pet Score: (?<score>\\d+)",
    )

    private const val PET_SCORE_ACHIEVEMENT = "400 Pet Score"
    private const val PET_EXP_ACHIEVEMENT = "Level 300 Pet"
    private const val TURTLE_ACHIEVEMENT = "Unmoveable"
    private val TURTLE = "TURTLE;4".toInternalName()
    private val shelmets = listOf("DWARF_TURTLE_SHELMET".toInternalName(), "HEPHAESTUS_SHELMET".toInternalName())
    private val SLIME_HAT = "SLIME_HAT".toInternalName()

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val petScoreAchievement = Achievement(
            name = "Oringo Competitor",
            description = "Oringo thinks true pet collectors have at least 400 Pet Score",
            userLuckAmount = 14f,
        )
        val petLevelAchievement = Achievement(
            name = "Over Achiever",
            description = "Have a Pet with enough XP to get Level 300",
            userLuckAmount = 30f,
        )
        val turtleAchievement = Achievement(
            name = "Have every anti-knockback item equipped".asComponent(),
            description = "Be ultra immune to knockback".asComponent(),
            userLuckAmount = 25f,
            secret = true,
        )
        event.register(petScoreAchievement, PET_SCORE_ACHIEVEMENT)
        event.register(petLevelAchievement, PET_EXP_ACHIEVEMENT)
        event.register(turtleAchievement, TURTLE_ACHIEVEMENT)
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnSkyblock = true)
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (AchievementManager.isCompleted(TURTLE_ACHIEVEMENT)) return
        if (!event.repeatSeconds(10)) return
        val pets = ProfileStorageData.petProfiles?.pets ?: return
        if (InventoryUtils.getHelmet()?.getInternalNameOrNull() != SLIME_HAT) return
        for (pet in pets) {
            if (pet.fauxInternalName == TURTLE && pet.heldItemInternalName in shelmets) {
                AchievementManager.completeAchievement(TURTLE_ACHIEVEMENT)
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!PetStorageApi.inMainPetMenuName()) return
        val pets = ProfileStorageData.petProfiles?.pets ?: return
        for (pet in pets) {
            val xp = pet.exp ?: 0.0
            if (xp >= 398_925_385) {
                AchievementManager.completeAchievement(PET_EXP_ACHIEVEMENT)
                break
            }
        }
        val lore = event.inventoryItems[47]?.getLoreComponent()?.reversed() ?: return
        for (line in lore) {
            petScorePattern.matchMatcher(line) {
                if (group("score").formatInt() >= 400) {
                    AchievementManager.completeAchievement(PET_SCORE_ACHIEVEMENT)
                }
            }
        }
    }
}
