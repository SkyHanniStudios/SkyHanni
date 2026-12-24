package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.Entity

/** Fired on the main thread after vanilla handled an entity event packet. [status] is a constant of the vanilla EntityEvent class. */
@PrimaryFunction("onEntityStatus")
class EntityStatusEvent<T : Entity>(
    entity: T,
    val status: Byte,
) : SkyHanniEntityEvent<T>(entity)
