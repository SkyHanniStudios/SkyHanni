package at.hannibal2.skyhanni.events.render

import at.hannibal2.skyhanni.events.entity.abstract.SkyHanniEntityEvent
import net.minecraft.world.entity.Entity

sealed class EntityRenderLayersEvent<T : Entity>(
    entity: T,
) : SkyHanniEntityEvent<T>(entity) {

    class Pre<T : Entity>(
        entity: T,
    ) : EntityRenderLayersEvent<T>(entity)
}
