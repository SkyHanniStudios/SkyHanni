package at.hannibal2.skyhanni.features.slayer.enderman

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.monster.Enderman

@SkyHanniModule
object EndermanSlayerHideParticles {

    @HandleEvent(onlyOnIsland = IslandType.THE_END)
    private fun onParticle(event: ParticleEvent) {
        if (!SlayerApi.config.enderman.hideParticles) return

        when (event.type) {
            ParticleTypes.LARGE_SMOKE,
            ParticleTypes.FLAME,
            ParticleTypes.WITCH,
            -> Unit

            else -> return
        }

        if (EntityUtils.getEntitiesInBoundingBox<Enderman>(event.location.boundingCenter(3.0)).isNotEmpty()) {
            event.cancel()
        }
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "slayer.endermanHideParticles", "slayer.endermen.hideParticles")
    }
}
