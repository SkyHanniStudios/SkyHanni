package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity

/** Base for events fired while an entity renders. */
@Suppress("MissingPrimaryFunction")
abstract class SkyHanniRenderEntityEvent<T : Entity>(entity: T) : SkyHanniEntityEvent<T>(entity) {

    // TODO replace all "cancel only" usages of this event. the only remaining stuff should be EntityTransparencyManager
    /**
     * This event gets called multiple times per frame per entity.
     * This is super inefficient, only use it if absolutely necessary, and then also only with heavy caching added.
     * For normal cases of "hide this entity" rather use [CheckRenderEntityEvent].
     */
    abstract class Positioned<T : LivingEntity>(
        entity: T,
        val x: Double,
        val y: Double,
        val z: Double,
    ) : SkyHanniRenderEntityEvent<T>(entity)

    @Deprecated("use CheckRenderEntityEvent instead")
    class Pre<T : LivingEntity>(
        entity: T,
        x: Double,
        y: Double,
        z: Double,
    ) : Positioned<T>(entity, x, y, z)

    @Deprecated("use CheckRenderEntityEvent instead")
    class Post<T : LivingEntity>(
        entity: T,
        x: Double,
        y: Double,
        z: Double,
    ) : Positioned<T>(entity, x, y, z)

    @Deprecated("use CheckRenderEntityEvent instead")
    open class Specials<T : LivingEntity>(
        entity: T,
        x: Double,
        y: Double,
        z: Double,
    ) : Positioned<T>(entity, x, y, z) {
        class Pre<T : LivingEntity>(
            entity: T,
            x: Double,
            y: Double,
            z: Double,
        ) : Specials<T>(entity, x, y, z)

        class Post<T : LivingEntity>(
            entity: T,
            x: Double,
            y: Double,
            z: Double,
        ) : Specials<T>(entity, x, y, z)
    }
}
