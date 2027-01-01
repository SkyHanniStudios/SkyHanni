package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity

@PrimaryFunction("onEntityHurt")
class EntityHurtEvent<T : Entity>(
    entity: T,
    val source: DamageSource,
    val amount: Float,
) : SkyHanniEntityEvent<T>(entity)
