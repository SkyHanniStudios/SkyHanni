package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity

@PrimaryFunction("onEntityDeath")
open class EntityDeathEvent<T : LivingEntity>(
    entity: T,
) : SkyHanniLivingEntityEvent<T>(entity)
