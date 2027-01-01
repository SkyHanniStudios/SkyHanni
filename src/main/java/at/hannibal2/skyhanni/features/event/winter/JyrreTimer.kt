package at.hannibal2.skyhanni.features.event.winter

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.SkyblockStat
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.ProfileJoinEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AutoUpdatingItemStack
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.Stopwatch
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addItemStack
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object JyrreTimer {

    private val config get() = SkyHanniMod.feature.event.winter.jyrreTimer

    /**
     * REGEX-TEST: §7You consumed a §r§6Refined Bottle of Jyrre §r§7and gained §r§b+300 Intelligence §r§7for §r§a60m§r§7!
     */
    @Suppress("MaxLineLength")
    private val drankBottlePattern by RepoPattern.pattern(
        "event.winter.drank.jyrre",
        "§7You consumed a §r§6Refined Bottle of Jyrre §r§7and gained §r§b\\+300${SkyblockStat.INTELLIGENCE.hypixelIcon} Intelligence §r§7for §r§a60m§r§7!",
    )
    private val boostDuration = 60.minutes
    private val elapsedBoost = Stopwatch(boostDuration)

    @HandleEvent
    fun onProfileJoin(event: ProfileJoinEvent) {
        elapsedBoost.set(boostDuration)
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.enabled.onToggle { updateStopwatch() }
    }

    @HandleEvent
    private fun onIslandJoin() = updateStopwatch()

    @HandleEvent
    private fun onIslandLeave() = updateStopwatch()

    private fun updateStopwatch() {
        if (isEnabled()) elapsedBoost.start() else elapsedBoost.pause()
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!isEnabled() || !drankBottlePattern.matches(event.message)) return
        elapsedBoost.set(0.seconds)
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!isEnabled()) return
        drawDisplay()?.let {
            config.pos.renderRenderable(it, posLabel = "Refined Jyrre Timer")
        }
    }

    private val displayIcon by AutoUpdatingItemStack("REFINED_BOTTLE_OF_JYRRE")

    private fun drawDisplay(): Renderable? {
        val remaining = boostDuration - elapsedBoost.getDuration()
        if (!remaining.isPositive() && !config.showInactive) return null

        return Renderable.horizontal {
            addItemStack(displayIcon)
            addString("§aJyrre Boost: ")
            addString(if (remaining.isPositive()) "§b${remaining.format()}" else "§cInactive!")
        }
    }

    private fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled.get()
}
