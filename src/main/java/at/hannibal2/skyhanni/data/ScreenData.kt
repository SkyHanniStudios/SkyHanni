package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.render.gui.GuiScreenOpenEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat

@SkyHanniModule
object ScreenData {
    private var closePending = false

    @HandleEvent
    private fun onGuiScreenOpen(event: GuiScreenOpenEvent) {
        if (closePending || event.gui != null || event.previousGui == null) return
        closePending = true
        DelayedRun.runNextTick {
            closePending = false
            if (MinecraftCompat.screen == null) InventoryCloseEvent("?", false).post()
        }
    }
}
