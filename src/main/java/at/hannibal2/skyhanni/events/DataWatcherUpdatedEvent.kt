package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Entity

@PrimaryFunction("onDataWatcherUpdate")
class DataWatcherUpdatedEvent<T : Entity>(
    entity: T,
    val updatedEntries: List<SynchedEntityData.DataItem<*>>,
) : SkyHanniEntityEvent<T>(entity)
