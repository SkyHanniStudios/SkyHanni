package at.hannibal2.skyhanni.features.event.spook

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.EventsJson
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.data.model.TabWidget
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.WidgetUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.Calculator
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.afterChange
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUnit
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CircularList
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object TheGreatSpook {
    private val config get() = SkyHanniMod.feature.event.spook
    private val needPrimalFear get() = config.primalFearNotification.get() || config.primalFearTimer

    private var isGreatSpookActive = false
    private var greatSpookTimeRange: ClosedRange<SimpleTimeMark>? = null
    private var greatSpookEndTime = SimpleTimeMark.farPast()

    private var timeUntilNextMob = SimpleTimeMark.farPast()
    private var mobCooldown = SimpleTimeMark.farPast()
    private var hasNotifiedPrimalFearReady = false

    private val fearReadyTask = ScheduledTask("primal fear ready") { notifyFearReady() }

    private fun updateMobCooldown() {
        val fear = SkyblockStat.FEAR.lastKnownValue ?: 0.0
        mobCooldown = timeUntilNextMob - (3 * fear).seconds
        if (!hasNotifiedPrimalFearReady) fearReadyTask.schedule(mobCooldown)
    }

    private fun notifyFearReady() {
        if (!SkyBlockUtils.inSkyBlock || !isGreatSpookActive || !config.primalFearNotification.get()) return
        SoundUtils.playPlingSound()
        hasNotifiedPrimalFearReady = true
    }

    private val publicSpeakingSolutions = CircularList(
        "I looove SkyHanni!",
        "Do you know SkyHanni? A cool mod for SkyBlock!",
        "Today is a good day to kill Spooky monsters.",
    )

    private val patternGroup = RepoPattern.group("event.greatspook")

    /**
     * REGEX-TEST: QUICK MATHS! Solve: (10*2)+12*5
     * REGEX-TEST: QUICK MATHS! Solve: 12x11
     */
    private val mathFearMessagePattern by patternGroup.pattern(
        "chat.math.colorless",
        "QUICK MATHS! Solve: (?<math>.*)",
    )

    /**
     * REGEX-TEST: [FEAR] Public Speaking Demon: Speak PlasticEating!
     */
    private val speakingFearMessagePattern by patternGroup.pattern(
        "chat.speaking.colorless",
        "\\[FEAR] Public Speaking Demon: (?:Speak|Say something interesting) (?<name>.*)!",
    )

    /**
     * REGEX-TEST: FEAR. A Primal Fear has been summoned!
     */
    private val primalFearSpawnPattern by patternGroup.pattern(
        "mob.spawn.colorless",
        "FEAR\\. A Primal Fear has been summoned!",
    )

    private fun mobCooldownText(): String = if (mobCooldown.isInFuture()) {
        "§5Next fear in: §b${
            mobCooldown.timeUntil().format(
                biggestUnit = TimeUnit.MINUTE,
                showMilliSeconds = false,
                showSmallerUnits = false,
            )
        }"
    } else "§5§lPrimal Fear Ready!"

    private fun timeLeftText(greatSpookEnd: SimpleTimeMark): String = if (greatSpookEnd.isInFuture()) {
        "§5Great Spook time left: §b${
            greatSpookEnd.timeUntil().format(
                biggestUnit = TimeUnit.DAY,
                maxUnits = 2,
            )
        }"
    } else {
        "§5§lThe Great Spook has ended!"
    }

    @HandleEvent(priority = HandleEvent.LOWEST)
    private fun onWidgetUpdate(event: WidgetUpdateEvent) {
        if (event.isWidget(TabWidget.STATS, TabWidget.DUNGEON_SKILLS_AND_STATS)) updateMobCooldown()
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.primalFearNotification.onEnable(::updateMobCooldown)
        val config = SkyHanniMod.feature.dev.debug.forceGreatSpook
        config.afterChange {
            if (config.get()) {
                isGreatSpookActive = true
                greatSpookEndTime = SimpleTimeMark.farFuture()
                updateMobCooldown()
            } else {
                val timeRange = greatSpookTimeRange
                if (timeRange == null) {
                    isGreatSpookActive = false
                    greatSpookEndTime = SimpleTimeMark.farPast()
                    return@afterChange
                }
                isGreatSpookActive = SimpleTimeMark.now() in timeRange
                greatSpookEndTime = timeRange.endInclusive
            }
        }
    }

    @HandleEvent
    private fun onIslandChange() {
        val currentTime = SimpleTimeMark.now()
        val timeRange = greatSpookTimeRange ?: run {
            isGreatSpookActive = false
            return
        }

        isGreatSpookActive = currentTime in timeRange
        if (isGreatSpookActive) updateMobCooldown()
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onGuiRenderOverlay() {
        if (!isGreatSpookActive) return

        if (config.primalFearTimer) {
            config.positionTimer.renderRenderable(Renderable.text(mobCooldownText()), posLabel = "Primal Fear Timer")
        }
        if (config.fearStatDisplay) SkyblockStat.FEAR.displayValue?.let {
            config.positionFear.renderRenderable(Renderable.text(it), posLabel = "Fear Stat Display")
        }
        if (config.greatSpookTimeLeft) greatSpookTimeRange?.let {
            config.positionTimeLeft.renderRenderable(Renderable.text(timeLeftText(it.endInclusive)), posLabel = "Great Spook Time Left")
        }
    }

    private fun mathSolver(query: String?) {
        val answer = query?.let { Calculator.calculateOrNull(it)?.toInt() } ?: run {
            ChatUtils.userError("Failed to solve $query!")
            return
        }
        ChatUtils.clickToActionOrDisable(
            "The answer is: §b$answer§e.",
            config.primalFearSolver::math,
            actionName = "send the answer",
            action = {
                HypixelCommands.allChat(answer.toString())
            },
        )
    }

    private fun publicSpeakingSolver() {
        val solution = publicSpeakingSolutions.next()
        ChatUtils.clickToActionOrDisable(
            "Solving Public Speaking puzzle for you.",
            config.primalFearSolver::publicSpeaking,
            actionName = "send a random string",
            action = {
                HypixelCommands.allChat(solution)
            },
            oneTimeClick = true,
        )
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isGreatSpookActive) return
        val message = event.cleanMessage
        if (primalFearSpawnPattern.matches(message)) {
            timeUntilNextMob = SimpleTimeMark.now().plus(6.minutes)
            hasNotifiedPrimalFearReady = false
            updateMobCooldown()
            if (SkyblockStat.FEAR.lastKnownValue == null && needPrimalFear) ChatUtils.userError(
                "Fear stat not found! Please enable the Stats widget and enable the Fear stat for the best results.",
                replaceSameMessage = true,
            )
            return
        }

        if (config.primalFearSolver.math) mathFearMessagePattern.matchMatcher(message) {
            DelayedRun.runNextTick {
                mathSolver(group("math"))
            }
        }

        if (config.primalFearSolver.publicSpeaking) speakingFearMessagePattern.matchMatcher(message) {
            DelayedRun.runNextTick {
                publicSpeakingSolver()
            }
        }
    }

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<EventsJson>("Events").greatSpook

        val startTime = data["start_time"] ?: SimpleTimeMark.farPast()
        val endTime = data["end_time"] ?: SimpleTimeMark.farPast()

        greatSpookTimeRange = startTime..endTime
        greatSpookEndTime = if (SkyHanniMod.feature.dev.debug.forceGreatSpook.get()) SimpleTimeMark.farFuture() else endTime
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Great Spook")

        event.addIrrelevant {
            add("isActive: $isGreatSpookActive")
            add("activeTimeRange: $greatSpookTimeRange")
            add("eventEndTime: $greatSpookEndTime")
            add("timeUntilNextMob: $timeUntilNextMob")
        }
    }
}
