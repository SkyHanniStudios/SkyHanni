package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.core.Holder
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute

/** Fired on the main thread for each attribute an attributes packet set on an entity, changed or not. */
@PrimaryFunction("onEntityAttributeUpdate")
class EntityAttributeUpdateEvent<T : LivingEntity>(
    entity: T,
    val attribute: Holder<Attribute>,
    val oldBase: Double,
    val newBase: Double,
) : SkyHanniLivingEntityEvent<T>(entity)
