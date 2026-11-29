package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.events.SkyHanniRenderEntityEvent
import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity

/** Fired before an entity health label renders. Set [text] to change the shown text. */
@PrimaryFunction("onEntityHealthRender")
class EntityHealthRenderEvent<T : Entity>(
    entity: T,
    var text: Component,
) : SkyHanniEntityEvent<T>(entity)
