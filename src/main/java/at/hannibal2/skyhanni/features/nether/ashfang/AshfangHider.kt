package at.hannibal2.skyhanni.features.nether.ashfang

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.features.combat.damageindicator.DamageIndicatorManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.compat.EntityCompat.getAllEquipment
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object AshfangHider {

    private val config get() = AshfangManager.config.hide

    @HandleEvent
    fun onParticle(event: ParticleEvent) {
        if (!AshfangManager.active || !config.particles) return
        event.cancel()
    }

    @HandleEvent(priority = HandleEvent.HIGH, onlyOnIsland = IslandType.CRIMSON_ISLE)
    private fun onCheckRender(event: EntityRenderCheckEvent<ArmorStand>) {
        if (!AshfangManager.active) return
        val entity = event.entity
        val hide = (config.damageSplash && DamageIndicatorManager.isDamageSplash(entity)) ||
            (config.particles && entity.getAllEquipment().any { it?.hoverName?.string == "Glowstone" })
        if (hide) event.cancel()
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "ashfang.hideDamageSplash", "crimsonIsle.ashfang.hide.damageSplash")
        event.move(2, "ashfang.hideParticles", "crimsonIsle.ashfang.hide.particles")
    }
}
