package at.hannibal2.skyhanni.events.render

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import net.minecraft.world.entity.Entity

// TODO, I'm redoing all of these already. -Dae
@Suppress("MissingPrimaryFunction")
sealed class EntityRenderLayersEvent<T : Entity>(
    entity: T,
) : SkyHanniEntityEvent<T>(entity) {

    class Pre<T : Entity>(
        entity: T,
    ) : EntityRenderLayersEvent<T>(entity)
}
