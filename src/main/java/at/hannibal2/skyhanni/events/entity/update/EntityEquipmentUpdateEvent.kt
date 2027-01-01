package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.SafeItemStack
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity

@PrimaryFunction("onEntityEquipmentUpdate")
class EntityEquipmentUpdateEvent<T : LivingEntity>(
    entity: T,
    val equipmentSlot: EquipmentSlot,
    val newItemStack: SafeItemStack?,
    val oldItemStack: SafeItemStack?,
) : SkyHanniLivingEntityEvent<T>(entity) {

    val isHead get() = equipmentSlot == HEAD
    val isChest get() = equipmentSlot == CHEST
    val isLeggings get() = equipmentSlot == LEGS
    val isFeet get() = equipmentSlot == FEET
    val isHand get() = equipmentSlot == MAINHAND
}
