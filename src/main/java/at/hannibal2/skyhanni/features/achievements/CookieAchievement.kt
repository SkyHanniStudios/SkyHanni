package at.hannibal2.skyhanni.features.achievements

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.BitsApi
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import kotlin.time.Duration.Companion.days

@SkyHanniModule
object CookieAchievement {

    private const val COOKIE_ACHIEVEMENT = "cookie fan"

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            name = "Cookie Monster Super Fan",
            description = "Get 6 months of Cookie Buff",
            userLuckAmount = 6f,
        )
        event.register(achievement, COOKIE_ACHIEVEMENT)
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onBoosterCookieUpdate() = checkExpiry()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onIslandJoin() = checkExpiry()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onConfigLoad() = checkExpiry()

    private fun checkExpiry() {
        if (AchievementManager.isCompleted(COOKIE_ACHIEVEMENT)) return
        val time = BitsApi.cookieBuffTime ?: return
        if (time.timeUntil() > 180.days) {
            AchievementManager.completeAchievement(COOKIE_ACHIEVEMENT)
        }
    }
}
