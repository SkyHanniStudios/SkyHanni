package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.EnumUtils.next
import at.hannibal2.skyhanni.utils.EnumUtils.previous
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

@SkyHanniModule
object ComputerTimeOffset {
    private val devConfig get() = SkyHanniMod.feature.dev
    private val config get() = SkyHanniMod.feature.misc
    private val timeoutMap: MutableMap<String, Int> = mutableMapOf()
    private val offsetFixLink by lazy {
        when {
            OSUtils.isWindows -> "https://support.microsoft.com/en-us/windows/dfaa7122-479f-5b98-2a7b-fa0b6e01b261"
            OSUtils.isLinux -> "https://unix.stackexchange.com/a/79116"
            OSUtils.isMac -> "https://support.apple.com/guide/mac-help/mchlp2996/mac"
            OSUtils.isSolaris -> "https://docs.oracle.com/cd/E53394_01/html/E54798/sysressysinfo-11048.html"
            else -> null
        }
    }

    private var stableRuns: Int = 0
    private var state = State.NORMAL
    private var offsetDuration: Duration? = null
    private var lastSystemTime = System.currentTimeMillis()
    private var timeoutWarned = SimpleTimeMark.farPast()
    private var checkJob: Job? = null

    enum class State(val duration: Duration) {
        NORMAL(1.seconds),
        SLOW(10.seconds),
        TOTALLY_OFF(INFINITE),
    }

    init {
        SkyHanniMod.launchIOCoroutine("computer time offset init", timeout = INFINITE) {
            while (state != State.TOTALLY_OFF) {
                val waited = state.duration
                delay(waited)
                detectTimeChange(waited)
            }
        }
    }

    private fun tryCheckOffset() {
        // probably a problem when the response somehow took longer than 1s?
        if (checkJob?.isActive == true) {
            stableRuns = 0
            state = state.next() ?: error("state is already TOTALLY_OFF")
            if (state == State.TOTALLY_OFF) ErrorManager.logErrorStateWithData(
                "Error when checking Computer Time Offset",
                "trying to check again even though the previous check is still not done",
            ) else if (state == State.SLOW) sendSlowDownMessage("took longer than normal")
            return
        } else if (stableRuns++ > 10 && state != State.NORMAL) {
            stableRuns = 0
            state = state.previous() ?: state
        }

        val wasOffsetBefore = (offsetDuration?.absoluteValue ?: 0.seconds) > 5.seconds
        checkJob = SkyHanniMod.launchIOCoroutine("computer time offset calculation") {
            offsetDuration = getNtpOffset(devConfig.ntpServer)
            offsetDuration?.let {
                tryDisplayOffset(wasOffsetBefore)
            }
        }
    }

    private fun sendSlowDownMessage(reason: String) = ChatUtils.chat(
        "Computer Time Offset calculation $reason. Checking less often now.",
    )

    private fun onKissOfDeath() {
        if (state != State.NORMAL) return
        stableRuns = 0
        state = State.SLOW
        sendSlowDownMessage("hit a rate limit")
    }

    private fun getNtpOffset(ntpServer: String): Duration? = runCatching {
        val timeouts = timeoutMap[ntpServer] ?: 0
        if (timeouts > 10) {
            if (timeoutWarned.passedSince() > 10.minutes) {
                timeoutMap[ntpServer] = 0
                timeoutWarned = SimpleTimeMark.now()
                ChatUtils.notifyOrDisable(
                    "NTP server $ntpServer is not responding ($timeouts failures). Check your connection, " +
                        "try disconnecting from any VPNs/proxies, or click here to change NTP servers.",
                    devConfig::ntpServer,
                )
            }
            return@runCatching null
        }
        SntpClient.getOffset(ntpServer)
    }.onFailure { e ->
        if (e is SntpClient.KissOfDeathException) {
            onKissOfDeath()
            return@onFailure
        } else if (e is SocketTimeoutException || e is UnknownHostException) {
            timeoutMap.addOrPut(ntpServer, 1)
            return@onFailure
        } else if (SkyBlockUtils.inSkyBlock && config.warnAboutPcTimeOffset) ErrorManager.logErrorWithData(
            e,
            "Failed to get NTP offset",
            "server" to ntpServer,
        ) else SkyHanniLogger.logger.error(e.stackTraceToString())
    }.getOrNull()

    private fun detectTimeChange(expectedDuration: Duration) {
        val currentSystemTime = SimpleTimeMark.now().toMillis()
        val timeDifference = (currentSystemTime - lastSystemTime).milliseconds
        lastSystemTime = currentSystemTime

        val deviation = timeDifference - expectedDuration

        if (deviation.absoluteValue > 1.seconds) {
            tryCheckOffset()
        } else if (state == State.SLOW && stableRuns++ > 10) {
            stableRuns = 0
            state = State.NORMAL
        }
    }

    private fun tryDisplayOffset(wasOffsetBefore: Boolean) {
        if (!config.warnAboutPcTimeOffset || !SkyBlockUtils.onHypixel) return
        val offsetDuration = offsetDuration?.absoluteValue?.takeIf {
            it >= 5.seconds
        } ?: run {
            if (wasOffsetBefore) ChatUtils.chat("Congratulations! Your computer's clock is now accurate.")
            return
        }

        ChatUtils.clickableLinkChat(
            "Your computer's clock is off by ${offsetDuration.format()}.\n" +
                "§ePlease update your time settings. Many features may not function correctly until you do.\n" +
                "§eClick here for instructions on how to fix your clock.",
            url = offsetFixLink ?: return,
            prefixColor = "§c",
            replaceSameMessage = true,
        )
    }

    @HandleEvent
    private fun onProfileJoin() {
        DelayedRun.runDelayed(5.seconds, ::tryCheckOffset)
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Computer Time Offset")

        if (state != State.NORMAL) {
            event.addData("state is $state")
            return
        }

        val offset = offsetDuration ?: run {
            event.addIrrelevant("not calculated yet")
            return
        }

        val relevant = offset.absoluteValue > 1.seconds
        if (relevant) {
            event.addData {
                add(offset.toString())
                offsetFixLink?.let {
                    add("Instructions on how to fix your clock can be found here:")
                    add(it)
                }
            }
        } else {
            event.addIrrelevant(offset.toString())
        }
    }
}
