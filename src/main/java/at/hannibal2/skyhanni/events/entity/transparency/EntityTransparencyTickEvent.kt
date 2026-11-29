package at.hannibal2.skyhanni.events.entity.transparency

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity

/**
 * Fires once per tick per entity, to check what opacity we should hide the entity with.
 * Requires [EntityTransparencyFeatureActiveEvent] set to active.
 */
@PrimaryFunction("onEntityTransparencyTick")
class EntityTransparencyTickEvent<T : LivingEntity>(
    entity: T,
) : SkyHanniLivingEntityEvent<T>(entity) {
    var newTransparency: Int? = null
}
