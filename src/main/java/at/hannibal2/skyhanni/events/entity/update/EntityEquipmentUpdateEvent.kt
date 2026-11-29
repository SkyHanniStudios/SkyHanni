package at.hannibal2.skyhanni.events.entity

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
) : SkyHanniLivingEntityEvent<T>(entity) {

    val isHead get() = equipmentSlot == EquipmentSlot.HEAD
    val isChest get() = equipmentSlot == EquipmentSlot.CHEST
    val isLeggings get() = equipmentSlot == EquipmentSlot.LEGS
    val isFeet get() = equipmentSlot == EquipmentSlot.FEET
    val isHand get() = equipmentSlot == EquipmentSlot.MAINHAND
}
