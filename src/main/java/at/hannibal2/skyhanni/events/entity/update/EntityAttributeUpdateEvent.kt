package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.core.Holder

@PrimaryFunction("onEntityAttributeUpdate")
class EntityAttributeUpdateEvent<T : LivingEntity>(
    entity: T,
    val attribute: Holder<Attribute>,
) : SkyHanniEntityEvent<T>(entity)
