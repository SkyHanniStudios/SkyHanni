package at.hannibal2.skyhanni.features.garden.pests

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.features.garden.plot.GardenPlotApi
import at.hannibal2.skyhanni.features.garden.plot.GardenPlotApi.plots
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.StringUtils.createCommaSeparatedList
import at.hannibal2.skyhanni.utils.StringUtils.pluralize
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.TimeUtils.timerColor
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text

@SkyHanniModule
object SprayDisplay {

    private val config get() = PestApi.config.spray
    private var onSprayablePlot = false
    private var currentSpray: GardenPlotApi.SprayData? = null

    private val expiryTask = ScheduledTask("spray expiry notification") { notifyExpired() }

    fun update() {
        if (!IslandType.GARDEN.isInIsland()) return
        val plot = GardenPlotApi.getCurrentPlot()?.takeUnless { it.isBarn() || it.greenhouse }
        onSprayablePlot = plot != null
        currentSpray = plot?.currentSpray

        val nextExpiry = plots.mapNotNull { it.unnotifiedSprayExpiry }.minOrNull() ?: return expiryTask.cancel()
        expiryTask.schedule(nextExpiry)
    }

    private fun notifyExpired() {
        if (!IslandType.GARDEN.isInIsland() || !config.expiryNotification.get()) return
        sendExpiredPlotsToChat(false)
        update()
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.expiryNotification.onEnable(::update)
        update()
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    private fun onIslandJoin() = update()

    @HandleEvent
    private fun onPlotChange() = update()

    private fun displayText(): String = currentSpray?.takeIf { it.expiry.isInFuture() }?.let {
        val timer = it.expiry.timeUntil()
        "§eSprayed with §a${it.type.displayName} §7- ${timer.timerColor("§b")}${timer.format()}"
    } ?: if (config.showNotSprayed) "§cNot sprayed!" else ""

    @HandleEvent(onlyOnSkyblock = true)
    fun onIslandChange(event: IslandChangeEvent) {
        if (!config.expiryNotification.get() || event.newIsland != IslandType.GARDEN) return
        sendExpiredPlotsToChat(true)
    }

    @HandleEvent(onlyOnIsland = IslandType.GARDEN)
    fun onGuiRenderOverlay() {
        if (!config.displayEnabled || !onSprayablePlot) return
        config.displayPosition.renderRenderable(Renderable.text(displayText()), posLabel = "Active Plot Spray Display")
    }

    private fun sendExpiredPlotsToChat(wasAway: Boolean) {
        val expiredPlots = plots.filter { it.isSprayExpired }
        if (expiredPlots.isEmpty()) return

        expiredPlots.forEach { it.markExpiredSprayAsNotified() }
        val wasAwayString = if (wasAway) "§7While you were away, your" else "§7Your"
        val plotString = expiredPlots.map { "§b${it.name}" }.createCommaSeparatedList("§7")
        val sprayString = "spray".pluralize(expiredPlots.size)
        val out = "$wasAwayString $sprayString on §aPlot §7- $plotString §7expired."
        ChatUtils.chat(out)
    }
}
