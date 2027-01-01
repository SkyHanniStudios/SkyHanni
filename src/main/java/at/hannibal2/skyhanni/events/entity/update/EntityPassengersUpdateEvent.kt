package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.Entity

/** Fired on the main thread after a passengers packet was applied to a vehicle. */
@PrimaryFunction("onEntityPassengersUpdate")
class EntityPassengersUpdateEvent<T : Entity>(
    entity: T,
    val oldPassengers: List<Entity>,
    val newPassengers: List<Entity>,
) : SkyHanniEntityEvent<T>(entity)
