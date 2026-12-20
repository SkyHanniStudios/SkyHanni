package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.utils.SafeItemStack
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand

enum class EntityGroupKind {
    PET,
    DEPLOYABLE,
    PREVIEW_NPC,
}

/**
 * One or more textured entities with consecutive ids and an optional name stand.
 */
class EntityGroup(
    val kind: EntityGroupKind,
    parts: List<LivingEntity>,
    val slot: EquipmentSlot,
    nameStand: ArmorStand?,
) {
    var parts: List<LivingEntity> = parts
        private set

    var nameStand: ArmorStand? = nameStand
        private set

    val lead: LivingEntity get() = parts.first()
    val id: Int get() = lead.id
    val entities: List<LivingEntity> get() = parts + listOfNotNull(nameStand)

    fun item(part: Int): SafeItemStack? = parts.getOrNull(part)?.getItemBySlot(slot)

    internal fun refresh(entity: LivingEntity) {
        parts = parts.map { if (it.id == entity.id) entity else it }
        if (entity is ArmorStand && nameStand?.id == entity.id) nameStand = entity
    }
}
