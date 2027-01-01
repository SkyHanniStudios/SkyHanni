package at.hannibal2.skyhanni.features.inventory.experimentationtable

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.ExperimentationTableApi
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SoundUtils
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GuardianReminder {

    private val config get() = SkyHanniMod.feature.inventory.experimentationTable
    private var lastInventoryOpen = SimpleTimeMark.farPast()

    @HandleEvent(onlyOnSkyblock = true)
    fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        if (!config.guardianReminder) return
        if (event.inventoryName != "Experimentation Table") return
        val opened = SimpleTimeMark.now()
        lastInventoryOpen = opened

        DelayedRun.runDelayed(200.milliseconds, ::warn)
        repeat(2) {
            DelayedRun.runDelayed(200.milliseconds + it.seconds) { if (lastInventoryOpen == opened) sendTitle() }
        }
    }

    private fun warn() {
        if (ExperimentationTableApi.hasGuardianPet()) return

        ChatUtils.clickToActionOrDisable(
            "Use a §9§lGuardian Pet §efor more Exp in the Experimentation Table.",
            config::guardianReminder,
            actionName = "open pets menu",
            action = { HypixelCommands.pet() },
        )
    }

    private fun sendTitle() {
        if (!config.guardianReminder || InventoryUtils.openInventoryName() != "Experimentation Table") return
        if (ExperimentationTableApi.hasGuardianPet()) return

        TitleManager.sendTitle(
            titleText = "§cWrong Pet equipped!",
            duration = 2.seconds,
            location = TitleManager.TitleLocation.INVENTORY,
        )
        SoundUtils.playPlingSound()
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(59, "inventory.helper.enchanting.guardianReminder", "inventory.experimentationTable.guardianReminder")
    }
}
