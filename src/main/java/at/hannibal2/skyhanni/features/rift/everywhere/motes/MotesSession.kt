package at.hannibal2.skyhanni.features.rift.everywhere.motes

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.achievements.Achievement
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.IslandLeaveEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.achievements.AchievementRegistrationEvent
import at.hannibal2.skyhanni.features.achievements.AchievementManager
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.NumberUtil.formatLong
import at.hannibal2.skyhanni.utils.NumberUtil.shortFormat
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.inPartialHours
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern

@SkyHanniModule
object MotesSession {

    private val config get() = SkyHanniMod.feature.rift.motes.motesPerSession

    private var initialMotes: Long? = null
    private var lifetimeMotes: Long? = null
    private var enterRiftTime = SimpleTimeMark.farPast()

    private val patternGroup = RepoPattern.group("rift.everywhere.motes")

    @RegexTest(" Lifetime Motes: 593,922")
    private val lifetimeMotesPattern by patternGroup.pattern(
        "lifetime-nocolor",
        "\\s+Lifetime Motes: (?<motes>[\\d,.]+)",
    )

    private const val MOTES_ACHIEVEMENT = "Mote Collector"

    @HandleEvent
    fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (!event.isWidget(TabWidget.RIFT_INFO)) return
        lifetimeMotesPattern.firstMatcher(event.widget.lines.map { it.string }) {
            val amount = group("motes").formatLong()
            if (initialMotes == null) {
                initialMotes = amount
                enterRiftTime = SimpleTimeMark.now()
            }
            // TODO move into RiftAPI, reuse in custom scoreboard maybe?
            lifetimeMotes = amount
            if (amount > 20_000_000) {
                AchievementManager.completeAchievement(MOTES_ACHIEVEMENT)
            }
        }
    }

    @HandleEvent
    fun onAchievementRegistration(event: AchievementRegistrationEvent) {
        val achievement = Achievement(
            name = "Mote Millionaire",
            description = "Become a millionaire 20 times over",
            userLuckAmount = 20f,
        )
        event.register(achievement, MOTES_ACHIEVEMENT)
    }

    @HandleEvent
    fun onIslandLeave(event: IslandLeaveEvent) {
        if (event.island == IslandType.THE_RIFT) {
            sendMotesInfo()
            initialMotes = null
            lifetimeMotes = null
        }
    }

    private fun sendMotesInfo() {
        if (!config) return
        val initial = initialMotes ?: return
        val current = lifetimeMotes ?: return
        val gained = current - initial
        if (gained < 1) return
        val timeInRift = enterRiftTime.passedSince()
        val motesPerHour = (gained / timeInRift.inPartialHours).toLong()
        val hover = buildList {
            add("§7Gained: §d${gained.addSeparators()} motes")
            add("§7Time spent: §d${timeInRift.format()}")
            add("§7Motes/h: §d${motesPerHour.addSeparators()}")
        }
        ChatUtils.hoverableChat(
            "Gained §d${gained.addSeparators()} motes §ethis Rift session! (§d${motesPerHour.shortFormat()}/h§e)",
            hover,
        )
    }
}
