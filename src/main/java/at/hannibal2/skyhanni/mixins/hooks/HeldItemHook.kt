package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.OwnInventoryData
import at.hannibal2.skyhanni.events.ItemInHandChangeEvent
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.world.entity.player.Inventory

object HeldItemHook {

    private data class HeldItem(val slot: Int, val stack: SafeItemStack, val isEmpty: Boolean)

    private var held = HeldItem(0, SafeItemStack.EMPTY, isEmpty = true)

    @JvmStatic
    fun onSetItem(inventory: Inventory) {
        check(inventory)
        if (inventory === MinecraftCompat.localPlayerOrNull?.inventory) OwnInventoryData.queueCheck()
    }

    @JvmStatic
    fun check(inventory: Inventory) {
        if (inventory !== MinecraftCompat.localPlayerOrNull?.inventory) return
        val stack = inventory.getItem(inventory.selectedSlot)
        val old = held
        held = HeldItem(inventory.selectedSlot, stack, stack.isEmpty)
        if (held != old) ItemInHandChangeEvent(old.slot, old.stack, held.slot, held.stack).post()
    }
}
