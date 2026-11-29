package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.events.entity.abstract.SkyHanniEntityEvent
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Entity

class DataWatcherUpdatedEvent<T : Entity>(
    entity: T,
    val updatedEntries: List<SynchedEntityData.DataItem<*>>,
) : SkyHanniEntityEvent<T>(entity)
