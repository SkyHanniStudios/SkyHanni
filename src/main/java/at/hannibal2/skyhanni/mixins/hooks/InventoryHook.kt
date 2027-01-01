package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.OwnInventoryData
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.world.entity.player.Inventory

object InventoryHook {

    private val armorSlots = 36..39
    private const val ARMOR_MENU_SLOT_SUM = 44

    @JvmStatic
    fun onSetItem(inventory: Inventory, slot: Int, stack: SafeItemStack) {
        if (slot !in armorSlots || inventory !== MinecraftCompat.localPlayerOrNull?.inventory) return
        OwnInventoryData.postArmorUpdate(stack, ARMOR_MENU_SLOT_SUM - slot)
    }
}
