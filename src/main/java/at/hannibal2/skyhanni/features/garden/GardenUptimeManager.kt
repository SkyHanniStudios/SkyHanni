package at.hannibal2.skyhanni.features.garden

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.garden.farming.CropClickEvent
import at.hannibal2.skyhanni.events.garden.pests.PestKillEvent
import at.hannibal2.skyhanni.events.garden.visitor.VisitorOpenEvent
import at.hannibal2.skyhanni.events.minecraft.WorldChangeEvent
import at.hannibal2.skyhanni.features.garden.tracker.CropFeverTracker
import at.hannibal2.skyhanni.features.garden.tracker.GardenBpsTracker
import at.hannibal2.skyhanni.features.garden.tracker.PestProfitTracker
import at.hannibal2.skyhanni.features.garden.tracker.RareCropTracker
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.tracker.GardenSession
import at.hannibal2.skyhanni.utils.tracker.SessionUptime
import at.hannibal2.skyhanni.utils.tracker.SkyHanniTracker
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GardenUptimeManager {
    private val config get() = GardenApi.config.trackerUptimeSettings
    private val trackerSet: Set<SkyHanniTracker<*, *>> = setOf(
        RareCropTracker.tracker,
        CropFeverTracker,
        PestProfitTracker,
        GardenBpsTracker.tracker,
    )
    private var lastActivity = SimpleTimeMark.farPast()
    private val afkTask = ScheduledTask("garden uptime afk timeout") { modify { it.pauseSessionUptime() } }

    @HandleEvent
    fun onConfigLoad(event: ConfigLoadEvent) {
        ConditionalUtils.onToggle(config.types) {
            modify { it.update() }
        }
        ConditionalUtils.onToggle(config.afkTimeout) {
            if (afkTask.isPending) scheduleAfkPause()
        }
    }

    @HandleEvent
    fun onWorldChange(event: WorldChangeEvent) {
        modify { it.pauseSessionUptime() }
    }

    private fun scheduleAfkPause() = afkTask.schedule(lastActivity + config.afkTimeout.get().seconds)

    private fun markActive() {
        lastActivity = SimpleTimeMark.now()
        scheduleAfkPause()
    }

    @HandleEvent
    fun onCropBreak(event: CropClickEvent) {
        // we do not want this tracker to be greedy, and exclude visitor/pest downtime whenever possible
        modify { it.swapActiveSession(SessionUptime.Garden(GardenSession.CROP), false) }
        markActive()
    }

    @HandleEvent
    fun onPestKill(event: PestKillEvent) {
        modify { it.swapActiveSession(SessionUptime.Garden(GardenSession.PEST)) }
        markActive()
    }

    @HandleEvent
    fun onVisitorOpen(event: VisitorOpenEvent) {
        modify { it.swapActiveSession(SessionUptime.Garden(GardenSession.VISITOR)) }
        markActive()
    }

    fun modify(modifyFunction: (SkyHanniTracker<*, *>) -> Unit) {
        trackerSet.forEach(modifyFunction)
    }
}
