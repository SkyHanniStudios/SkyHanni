package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity

/** Fired on the main thread after vanilla handled a damage event packet for an entity. */
@PrimaryFunction("onEntityDamage")
class EntityDamageEvent<T : Entity>(
    entity: T,
    val source: DamageSource,
) : SkyHanniEntityEvent<T>(entity)
