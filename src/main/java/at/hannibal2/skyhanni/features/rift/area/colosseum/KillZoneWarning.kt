package at.hannibal2.skyhanni.features.rift.area.colosseum

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleContext
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.data.title.TitleManager.TitleAddType
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.inPartialSeconds
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object KillZoneWarning {
    private val config get() = SkyHanniMod.feature.rift.area.colosseum

    private val patternGroup = RepoPattern.group("rift.colosseum.bacte")

    /**
     * REGEX-TEST: §a⚠ §r§cGet back in the arena or you will DIE! §r§a⚠
     * REGEX-TEST: §a⚠ §r§cGet back in the arena or you will DIE!!! §r§a⚠
     * REGEX-TEST: §a⚠ §r§cGet back in the arena or you will DIE!!!!!! §r§a⚠
     * REGEX-TEST: §a⚠ §r§cGet back in the arena or you will DIE!!!!!!!!!!!! §r§a⚠
     */
    private val killZonePattern by patternGroup.pattern(
        "chat.kill-zone",
        "§a⚠ §r§cGet back in the arena or you will DIE(?<exclamation>!+) §r§a⚠"
    )

    private val sound by lazy { SoundUtils.createSound("entity.experience_orb.pickup", 0.0f, isWarning = true) }

    private var title: TitleContext? = null

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onChatMessage(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled()) return
        killZonePattern.matchMatcher(event.message) {
            sound.playSound()
            val warningLevel = group("exclamation").length
            showTitle(timeLeft = 250.milliseconds * (12 - warningLevel))
        }
    }

    private fun showTitle(timeLeft: Duration) {
        if (!timeLeft.isPositive()) return
        val killDeadline = timeLeft.fromNow()
        title?.stop()
        title = TitleManager.sendTitle(
            "§cGet back in the arena!",
            duration = minOf(timeLeft, 300.milliseconds),
            addType = TitleAddType.FORCE_FIRST,
            noDuplicates = false,
            liveSubtitle = { killDeadline.formatTimeLeft() },
        )
    }

    private fun SimpleTimeMark.formatTimeLeft(): String {
        val timeLeft = timeUntil().coerceAtLeast(Duration.ZERO)
        return String.format(Locale.US, "§7%.2fs left", timeLeft.inPartialSeconds)
    }

    fun isEnabled() = RiftApi.inColosseum() && config.killZoneWarning
}
