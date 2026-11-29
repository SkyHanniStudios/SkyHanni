package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity

@PrimaryFunction("onEntityHealthDisplay")
class EntityHealthDisplayEvent<T : Entity>(
    entity: T,
    var text: Component,
) : SkyHanniEntityEvent<T>(entity)
