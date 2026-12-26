package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.utils.EntityUtils.baseMaxHealth
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.orNull
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.decoration.ArmorStand

// TODO replace all function calls outside the clas with the equivalents inside the class, then remove the function.
/**
 * This is a compatibility layer that helps with multiple minecraft versions and mixins.
 * This class should be used in utils/data/api classes and not in feature classes.
 */
object EntityCompat {

    fun ArmorStand.getStandHelmet(): SafeItemStack = this.getItemBySlot(EquipmentSlot.HEAD)
    fun Mob.getEntityHelmet(): SafeItemStack = this.getItemBySlot(EquipmentSlot.HEAD)
    fun LivingEntity.getAllEquipment() = this.equipment.items.values.toTypedArray()
    fun ArmorStand.getHandItem(): SafeItemStack = this.getItemBySlot(EquipmentSlot.MAINHAND)

    fun ArmorStand.getInventoryItems(): Array<SafeItemStack> =
        arrayOf(
            getItemBySlot(EquipmentSlot.MAINHAND),
            getItemBySlot(EquipmentSlot.FEET),
            getItemBySlot(EquipmentSlot.LEGS),
            getItemBySlot(EquipmentSlot.CHEST),
            getItemBySlot(EquipmentSlot.HEAD),
            getItemBySlot(EquipmentSlot.OFFHAND),
        )

    fun ArmorStand.getEquipmentSlots(): Map<EquipmentSlot, SafeItemStack?> =
        EquipmentSlot.entries.associateWith { getItemBySlot(it).orNull() }

    fun LivingEntity.findHealthReal(): Float = health.takeIf {
        it != 1024f
    } ?: baseMaxHealth.toFloat()

}
