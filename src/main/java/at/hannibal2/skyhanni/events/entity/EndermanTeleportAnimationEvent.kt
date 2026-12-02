package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.events.entity.generic.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
//~ if < 26.3 'Enderman' -> 'EnderMan'
import net.minecraft.world.entity.monster.Enderman

/** Fired before an enderman teleports client side. Cancel to suppress the teleport animation. */
@PrimaryFunction("onEndermanTeleportAnimation")
class EndermanTeleportAnimationEvent(
    //~ if < 26.3 'Enderman' -> 'EnderMan'
    entity: Enderman,
    //~ if < 26.3 'Enderman' -> 'EnderMan'
) : SkyHanniLivingEntityEvent<Enderman>(entity)
