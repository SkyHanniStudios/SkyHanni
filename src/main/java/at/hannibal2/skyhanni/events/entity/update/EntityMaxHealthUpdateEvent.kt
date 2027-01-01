package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity

@PrimaryFunction("onEntityMaxHealthUpdate")
class EntityMaxHealthUpdateEvent<T : LivingEntity>(
    entity: T,
    val maxHealth: Int,
) : SkyHanniLivingEntityEvent<T>(entity)
