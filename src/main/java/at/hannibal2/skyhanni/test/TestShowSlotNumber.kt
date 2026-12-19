package at.hannibal2.skyhanni.test

import at.hannibal2.skyhanni.api.DevConfigAccess
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.RenderInventoryItemTipEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld

@SkyHanniModule
object TestShowSlotNumber {

    @HandleEvent
    fun onRenderItemTip(event: RenderInventoryItemTipEvent) {
        if (DevConfigAccess.tools.showSlotNumberKey.isKeyHeld()) {
            val slotIndex = event.slot.containerSlot
            event.stackTip = "$slotIndex"
        }
    }
}
