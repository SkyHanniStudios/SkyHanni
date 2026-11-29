package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity

/** Base for events fired while an entity renders. */
abstract class SkyHanniRenderEntityEvent<T : Entity>(entity: T) : SkyHanniEntityEvent<T>(entity) {

    @Deprecated("use CheckRenderEntityEvent instead")
    open class Specials<T : LivingEntity>(
        entity: T,
        open val x: Double,
        open val y: Double,
        open val z: Double,
    ) : SkyHanniRenderEntityEvent<T>(entity) {
        class Pre<T : LivingEntity>(
            entity: T,
            x: Double,
            y: Double,
            z: Double,
        ) : Specials<T>(entity, x, y, z)
    }
}
