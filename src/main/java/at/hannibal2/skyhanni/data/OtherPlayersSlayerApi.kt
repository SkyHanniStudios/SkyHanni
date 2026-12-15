package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.mob.MobCategory
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.entity.generic.SlayerEntityDeathEvent
import at.hannibal2.skyhanni.features.slayer.SlayerType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.compat.findHealthReal

@SkyHanniModule
object OtherPlayersSlayerApi {

    @HandleEvent
    private fun onSkyblockMobDeSpawn(event: MobEvent.DeSpawn.SkyblockMob) {
        val mob = event.mob

        // no death, rather despawn because too far away
        if (mob.baseEntity.findHealthReal() != 0f) return

        if (mob.category != MobCategory.SLAYER) return

        val owner = mob.owner?.ownerName
        val tier = mob.levelOrTier
        val name = mob.name
        val slayerType = SlayerType.getByName(name) ?: run {
            ErrorManager.logErrorStateWithData(
                "Unknown slayer type found", "unknown slayer",
                "name" to name,
            )
            return
        }

        SlayerEntityDeathEvent(mob.baseEntity, slayerType, tier, owner).post()
    }
}
