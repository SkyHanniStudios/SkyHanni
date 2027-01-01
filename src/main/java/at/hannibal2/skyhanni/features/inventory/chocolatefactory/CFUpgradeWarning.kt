package at.hannibal2.skyhanni.features.inventory.chocolatefactory

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.ProfileJoinEvent
import at.hannibal2.skyhanni.features.fame.ReminderUtils
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.ScheduledTask
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.TimeUtils.minutes
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CFUpgradeWarning {

    private val config get() = CFApi.config.chocolateUpgradeWarnings
    private val profileStorage get() = CFApi.profileStorage

    private var lastUpgradeWarning = SimpleTimeMark.farPast()
    private var lastUpgradeSlot = -1
    private var lastUpgradeLevel = 0

    private val warningTask = ScheduledTask("chocolate upgrade warning") { warn() }

    fun scheduleWarning() {
        val availableAt = profileStorage?.bestUpgradeAvailableAt?.takeUnless { it.isFarPast() } ?: return warningTask.cancel()
        val warnInterval = config.timeBetweenWarnings.get().minutes.coerceAtLeast(1.seconds)
        warningTask.schedule(maxOf(availableAt, lastUpgradeWarning + warnInterval))
    }

    @HandleEvent
    private fun onConfigLoad() {
        with(CFApi.config) { ConditionalUtils.onToggle(enabled, customReminder.enabled, observer = ::scheduleWarning) }
        ConditionalUtils.onToggle(config.upgradeWarning, config.timeBetweenWarnings, observer = ::scheduleWarning)
        scheduleWarning()
    }

    @HandleEvent
    private fun onIslandJoin() = scheduleWarning()

    @HandleEvent
    private fun onBusyEnd() = scheduleWarning()

    private fun warn() {
        if (!CFApi.isEnabled() || !config.upgradeWarning.get()) return
        if (ReminderUtils.isBusy() || CFCustomReminder.isActive()) return
        lastUpgradeWarning = SimpleTimeMark.now()
        scheduleWarning()
        if (config.upgradeWarningSound) {
            SoundUtils.playBeepSound()
        }
        if (CFApi.inChocolateFactory) return
        ChatUtils.clickToActionOrDisable(
            "You have a Chocolate factory upgrade available to purchase!",
            config::upgradeWarning,
            actionName = "open Chocolate Factory",
            action = { HypixelCommands.chocolateFactory() },
        )
    }

    @HandleEvent
    fun onProfileChange(event: ProfileJoinEvent) {
        lastUpgradeWarning = SimpleTimeMark.farPast()
        scheduleWarning()
    }

    fun checkUpgradeChange(slot: Int, level: Int) {
        if (slot != lastUpgradeSlot || level != lastUpgradeLevel) {
            lastUpgradeWarning = SimpleTimeMark.now()
            lastUpgradeSlot = slot
            lastUpgradeLevel = level
        }
        scheduleWarning()
    }
}
