package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.features.slayer.SlayerType
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import net.minecraft.world.entity.LivingEntity

/** Fired when a slayer boss despawns at zero health, including bosses owned by other players. */
@PrimaryFunction("onSlayerEntityDeath")
class SlayerEntityDeathEvent(
    entity: LivingEntity,
    val slayerType: SlayerType,
    val tier: Int,
    val owner: String?,
) : EntityDeathEvent<LivingEntity>(entity)
