package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.api.event.GenericSkyHanniEvent
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity

/** Base for events about one entity. The entity class is the generic filter type for listeners. */
abstract class SkyHanniEntityEvent<T : Entity>(val entity: T) : GenericSkyHanniEvent<T>(entity.javaClass)

/** Base for events about one living entity. */
abstract class SkyHanniLivingEntityEvent<L : LivingEntity>(entity: L) : SkyHanniEntityEvent<L>(entity)
