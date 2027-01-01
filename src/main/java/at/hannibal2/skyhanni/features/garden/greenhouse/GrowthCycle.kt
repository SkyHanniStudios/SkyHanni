package at.hannibal2.skyhanni.features.garden.greenhouse

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.ProfileStorageData
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.ItemUtils.getLoreComponent
import at.hannibal2.skyhanni.utils.RegexUtils.firstMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.timerColor
import at.hannibal2.skyhanni.utils.compat.append
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.ChatFormatting
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object GrowthCycle {

    private val config get() = SkyHanniMod.feature.garden.greenhouse
    private val storage get() = ProfileStorageData.profileSpecific?.garden?.greenhouse

    val patternGroup = RepoPattern.group("garden.greenhouse.growthcycle")

    /**
     * REGEX-TEST: Next Stage: 1h 40m 20s
     * REGEX-TEST: Next Stage: 40m 20s
     * REGEX-TEST: Next Stage: 20m 1s
     * REGEX-TEST: Next Stage: 20s
     */
    val nextStagePattern by patternGroup.pattern(
        "nextstage",
        "Next Stage: (?<time>(?:\\d\\d?[hms] ?)+)",
    )

    private var nextCycle = SimpleTimeMark.farPast()
    private var hasNotified = true

    private val readyTask = ScheduledTask("greenhouse growth stage") { notifyReady() }

    private fun scheduleReady() {
        if (!hasNotified) readyTask.schedule(nextCycle)
    }

    @HandleEvent
    private fun onConfigLoad() {
        nextCycle = storage?.nextCycle ?: SimpleTimeMark.farPast()
        config.showDisplay.onEnable(::scheduleReady)
        scheduleReady()
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (!GreenhouseUtils.cropDiagnosticInventory.isInside()) return
        val item = event.inventoryItemsWithNull[20] ?: return
        val lore = item.getLoreComponent()

        nextStagePattern.firstMatcher(lore.map { it.string }) {
            val timeString = group("time")
            val duration = TimeUtils.getDurationOrNull(timeString) ?: return
            nextCycle = duration.fromNow()
            storage?.nextCycle = nextCycle
            hasNotified = false
            scheduleReady()
        }
    }

    private fun notifyReady() {
        if (!SkyBlockUtils.onHypixel || !config.showDisplay.get()) return
        hasNotified = true
        SoundUtils.playPlingSound()
        ChatUtils.chat(
            componentBuilder {
                append("Greenhouse Growth Stage is ready in the Garden") {
                    withColor(ChatFormatting.GREEN)
                }
            },
        )
    }

    private fun drawDisplay(): Renderable? {
        if (nextCycle.passedSince() > 60.minutes) return null
        val timeUntil = nextCycle.timeUntil()
        val color = timeUntil.timerColor("§a")
        val formatted = if (nextCycle.isInPast()) {
            "§cOVERDUE"
        } else {
            if (config.onlyShowWhenOverdue) return null
            "$color${timeUntil.format(maxUnits = 2)}"
        }
        return Renderable.text("§6Next Greenhouse Growth Stage: $formatted")
    }

    @HandleEvent
    fun onGuiRenderOverlay() {
        if (!config.showDisplay.get()) return

        drawDisplay()?.let {
            config.position.renderRenderable(it, posLabel = "Growth Cycle Timer")
        }
    }
}
