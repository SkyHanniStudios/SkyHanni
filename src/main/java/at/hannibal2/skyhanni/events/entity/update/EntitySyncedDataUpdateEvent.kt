package at.hannibal2.skyhanni.events.entity.update

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.world.entity.Entity

/** Fired on the main thread after a synced data packet was applied. Holds every sent entry, changed or not. */
@PrimaryFunction("onEntitySyncedDataUpdate")
class EntitySyncedDataUpdateEvent<T : Entity>(
    entity: T,
    val changes: List<Change>,
) : SkyHanniEntityEvent<T>(entity) {

    /** One sent entry: the value the entity held before the packet and the value the packet set. */
    class Change(val accessor: EntityDataAccessor<*>, val old: Any?, val value: Any?)
}
