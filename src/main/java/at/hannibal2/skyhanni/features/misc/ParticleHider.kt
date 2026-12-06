package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.OwnInventoryArmorUpdateEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.features.dungeon.DungeonApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.getEntitiesNearby
import at.hannibal2.skyhanni.utils.SkyBlockItemModifierUtils.getArmorDye
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.core.particles.ParticleType
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball

@SkyHanniModule
object ParticleHider {

    private val config get() = SkyHanniMod.feature.misc.particleHiders

    private val smokeTypes = setOf(
        ParticleTypes.SMOKE,
        ParticleTypes.LARGE_SMOKE,
    )
    private fun inM7Boss() = DungeonApi.inDungeon() && DungeonApi.dungeonFloor == "M7" && DungeonApi.inBossRoom
    private val OBTRUSIVE_DYES_AND_PARTICLES = mapOf(
        "DYE_SLUDGE" to ParticleTypes.COPPER_FIRE_FLAME,
        "DYE_SPIRIT" to ParticleTypes.BUBBLE,
        "DYE_SPOOKY" to ParticleTypes.SCULK_SOUL,
    )
    private val wornDyes: MutableMap<Int, String?> = mutableMapOf()

    @HandleEvent
    fun onParticle(event: ParticleEvent) {
        with(event) {
            val conditions = setOf(
                (config.hideFarParticles && distanceToPlayer > config.farParticleDistance && !inM7Boss()),
                (
                    config.hideCloseRedstoneParticles && type == ParticleTypes.DUST &&
                        distanceToPlayer < config.nearbyParticleDistance
                    ),
                (
                    config.hideFireballParticles && type in smokeTypes &&
                        event.location.getEntitiesNearby<SmallFireball>(config.nearbyParticleDistance.toDouble())
                            .isNotEmpty()
                    ),
                (
                    config.hideDyeParticles && distanceToPlayer < config.nearbyParticleDistance &&
                        shouldHideDyeParticles(type)
                    ),
            )

            if (conditions.any { it }) event.cancel()
        }
    }

    @HandleEvent(OwnInventoryArmorUpdateEvent::class)
    private fun onArmorUpdate(event: OwnInventoryArmorUpdateEvent) {
        val dye = event.itemStack.getArmorDye()?.asString() ?: return
        if (dye in OBTRUSIVE_DYES_AND_PARTICLES.keys) {
            wornDyes[event.slot] = dye
        } else {
            wornDyes[event.slot] = null
        }
    }

    @JvmStatic
    fun shouldHideBlockParticles(): Boolean {
        val config = config.blockBreakParticle
        return when {
            !config.hide -> false
            config.onlyInGarden -> IslandType.GARDEN.isInIsland()
            else -> true
        }
    }

    @JvmStatic
    fun shouldHideFireParticles() = MinecraftCompat.localWorldExists && config.hideFireBlockParticles

    @JvmStatic
    fun shouldHideBlazeParticles() = MinecraftCompat.localWorldExists && config.hideBlazeParticles

    @JvmStatic
    fun shouldHideFireballParticles() = MinecraftCompat.localWorldExists && config.hideFireballParticles

    fun shouldHideDyeParticles(particle: ParticleType<*>) =
        wornDyes.values.any { particle == OBTRUSIVE_DYES_AND_PARTICLES[it] }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "misc.hideBlazeParticles", "misc.particleHiders.hideBlazeParticles")
        event.move(3, "misc.hideEndermanParticles", "misc.particleHiders.hideEndermanParticles")
        event.move(3, "misc.hideFarParticles", "misc.particleHiders.hideFarParticles")
        event.move(3, "misc.hideFireballParticles", "misc.particleHiders.hideFireballParticles")
        event.move(3, "misc.hideCloseRedstoneparticles", "misc.particleHiders.hideCloseRedstoneParticles")
        event.move(3, "misc.hideFireBlockParticles", "misc.particleHiders.hideFireBlockParticles")
        event.move(3, "misc.hideSmokeParticles", "misc.particleHiders.hideSmokeParticles")
    }
}
