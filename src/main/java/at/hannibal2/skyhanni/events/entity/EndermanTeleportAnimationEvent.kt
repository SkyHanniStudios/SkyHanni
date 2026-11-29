package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.events.entity.abstract.SkyHanniLivingEntityEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.monster.EnderMan

/** Fired before an enderman teleports client side. Cancel to suppress the teleport animation. */
@PrimaryFunction("onEndermanTeleportAnimation")
class EndermanTeleportAnimationEvent(
    entity: EnderMan,
) : SkyHanniLivingEntityEvent<EnderMan>(entity)
