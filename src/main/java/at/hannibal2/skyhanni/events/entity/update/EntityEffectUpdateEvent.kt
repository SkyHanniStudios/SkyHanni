package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.core.Holder
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.LivingEntity

/** Fired on the main thread after a mob effect packet added, replaced or removed an effect of an entity. */
@PrimaryFunction("onEntityEffectUpdate")
class EntityEffectUpdateEvent<T : LivingEntity>(
    entity: T,
    val effect: Holder<MobEffect>,
    val oldEffect: MobEffectInstance?,
) : SkyHanniLivingEntityEvent<T>(entity) {
    val newEffect: MobEffectInstance? = entity.getEffect(effect)
}
