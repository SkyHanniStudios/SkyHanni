package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addNotNull
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand

enum class EntityGroupKind { PET, DEPLOYABLE, PREVIEW_NPC }

enum class EntityGroupCandidate { STAND, NPC }

/**
 * One or more textured entities with consecutive ids and an optional name stand.
 */
class EntityGroup(
    val kind: EntityGroupKind,
    private var parts: List<LivingEntity>,
    val slot: EquipmentSlot,
    private var nameStand: ArmorStand?,
) {
    fun getParts(): List<LivingEntity> = parts
    fun getNameStand(): ArmorStand? = nameStand

    val lead get() = parts.first()
    val id get() = lead.id
    val entities: List<LivingEntity>
        get() = buildList {
            addAll(parts)
            addNotNull(nameStand)
        }

    internal fun update(parts: List<LivingEntity>, nameStand: ArmorStand?) {
        this.parts = parts
        this.nameStand = nameStand
    }

    internal fun refresh(entity: LivingEntity) {
        parts = parts.map { if (it.id == entity.id) entity else it }
        if (entity is ArmorStand && nameStand?.id == entity.id) nameStand = entity
    }
}
