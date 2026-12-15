package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.Entity

/**
 * This event is already cached and only fires 5 times per second per entity.
 * This means the changed visibility state can take up to 200ms until it updates.
 * This is a cached version similarly to [SkyHanniRenderEntityEvent].
 * Do not use this event when you want to do further render calls!
 * Internally we directly mixin to shouldRender.
 */
@PrimaryFunction("onCheckRenderEntity")
class CheckRenderEntityEvent<T : Entity>(
    entity: T,
    val camX: Double,
    val camY: Double,
    val camZ: Double,
) : SkyHanniEntityEvent<T>(entity)
