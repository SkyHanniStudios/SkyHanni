package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity

@PrimaryFunction("onEntityMaxHealthUpdate")
class EntityMaxHealthUpdateEvent(
    entity: LivingEntity,
    val maxHealth: Int,
) : SkyHanniLivingEntityEvent<LivingEntity>(entity)
