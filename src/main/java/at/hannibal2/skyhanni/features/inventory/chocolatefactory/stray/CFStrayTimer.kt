package at.hannibal2.skyhanni.features.inventory.chocolatefactory.stray

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.HoppityEggLocationsJson
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.events.IslandChangeEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.hoppity.EggFoundEvent
import at.hannibal2.skyhanni.events.inventory.AttemptedInventoryCloseEvent
import at.hannibal2.skyhanni.features.event.hoppity.HoppityEggType
import at.hannibal2.skyhanni.features.inventory.chocolatefactory.CFApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SimpleTimeMark.Companion.fromNow
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.inPartialSeconds
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CFStrayTimer {

    private val config get() = SkyHanniMod.feature.event.hoppityEggs.strayTimer
    private var timer: Duration = Duration.ZERO
        get() = endMark?.timeUntil()?.coerceAtLeast(Duration.ZERO) ?: field
    private var endMark: SimpleTimeMark? = null
    private val pingTask = ScheduledTask("stray timer ping") { ping() }
    private var destructiveSlots: Set<Int> = emptySet()

    @HandleEvent
    fun onEggFound(event: EggFoundEvent) {
        timer = when (event.type) {
            // If a stray is found, the timer is no longer relevant
            HoppityEggType.STRAY -> Duration.ZERO
            // Only reset the timer for meal entries, and hitman/visitor rabbits
            in HoppityEggType.resettingEntries, HoppityEggType.HITMAN, HoppityEggType.VISITOR -> 30.seconds
            else -> return
        }
        stopTimer()
        startTimer()
    }

    @HandleEvent
    fun onIslandChange(event: IslandChangeEvent) {
        timer = Duration.ZERO
        stopTimer()
    }

    @HandleEvent
    fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (timer == Duration.ZERO) return
        if (!CFApi.inChocolateFactory) {
            timer = 30.seconds
            stopTimer()
        }
        startTimer()
    }

    @HandleEvent
    private fun onInventoryFullyOpened() = startTimer()

    @HandleEvent
    fun onInventoryClose(event: InventoryCloseEvent) {
        if (timer == Duration.ZERO) return
        // Reset the timer when the inventory is closed prematurely
        timer = 30.seconds
        stopTimer()
    }

    private fun stopTimer() {
        endMark = null
        pingTask.cancel()
    }

    private fun startTimer() {
        if (endMark != null || !isEnabled()) return
        val end = timer.fromNow()
        endMark = end
        pingTask.schedule(end - config.dingForTimer.seconds)
    }

    private fun ping() {
        if (!isEnabled()) return
        SoundUtils.playPlingSound()
        val nextPing = 1.seconds.fromNow()
        if (endMark?.let { nextPing < it } == true) pingTask.schedule(nextPing)
    }

    @HandleEvent
    fun onChestGuiRender(event: GuiRenderEvent.ChestGuiOverlayRenderEvent) {
        if (!isEnabled()) return
        config.strayTimerPosition.renderRenderable(getTimerRenderable(), posLabel = "Stray Timer")
    }

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        destructiveSlots = event.getConstant<HoppityEggLocationsJson>("HoppityEggLocations").destructiveSlots
    }

    @HandleEvent(priority = HandleEvent.HIGHEST)
    fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        if (!isEnabled() || !config.blockClosing) return
        if (KeyboardManager.isShiftKeyDown()) return
        if (event.slotId !in destructiveSlots) return
        event.sendPreventCloseTitle()
    }

    @HandleEvent
    fun onAttemptedInventoryClose(event: AttemptedInventoryCloseEvent) {
        if (!config.blockClosing || !isEnabled()) return
        event.sendPreventCloseTitle()
    }

    private fun getTimerRenderable() = Renderable.vertical(
        Renderable.text("§eStray Timer"),
        Renderable.text("§b${String.format(Locale.US, "%.2f", timer.inPartialSeconds)}s"),
    )

    private fun SkyHanniEvent.Cancellable.sendPreventCloseTitle() {
        TitleManager.sendTitle(
            "§cStray Timer Prevented Close",
            subtitleText = "§7Hold §eShift §7to bypass",
            duration = 5.seconds,
            location = TitleManager.TitleLocation.INVENTORY,
        )
        SoundUtils.playErrorSound()
        cancel()
    }

    private fun isEnabled() = config.enabled && InventoryUtils.openInventoryName() == "Chocolate Factory" && timer > Duration.ZERO
}
