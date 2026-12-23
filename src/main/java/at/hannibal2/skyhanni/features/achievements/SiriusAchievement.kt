package at.hannibal2.skyhanni.features.achievements

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher

@SkyHanniModule
object SiriusAchievement {

    @RegexTest("[NPC] Lucius: You've purchased 15 items from the Dark Auction.")
    private val daItemsPattern by AchievementManager.patternGroup.pattern(
        "da-item-count",
        "\\[NPC] Lucius: You've purchased (?<count>\\d+) items from the Dark Auction.",
    )
    private const val DA_ACHIEVEMENT = "20 items da"

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            name = "Adopted by Sirius",
            description = "Buy 20 items from Sirius",
            userLuckAmount = 20f,
        )
        event.register(achievement, DA_ACHIEVEMENT)
    }

    @HandleEvent(onlyOnIsland = IslandType.HUB)
    fun onChat(event: SkyHanniChatEvent.Allow) {
        daItemsPattern.matchMatcher(event.cleanMessage) {
            if (group("count").toInt() >= 20) {
                AchievementManager.completeAchievement(DA_ACHIEVEMENT)
            }
        }
    }
}
