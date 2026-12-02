package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.ActionBarUpdateEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.entity.EndermanTeleportAnimationEvent
import at.hannibal2.skyhanni.events.render.BlockOverlayRenderEvent
import at.hannibal2.skyhanni.events.render.OverlayType
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.core.particles.ParticleTypes

/**
 *  I need these features in my dev env
 */
@SkyHanniModule
object MiscFeatures {

    @RegexTest("§6§LCHICKEN RACING §e00:26.842     §b2/9   §a§lJUMP")
    private val chickenRacePattern by RepoPattern.pattern(
        "misc.chickenrace.active",
        "(?:§.)*CHICKEN RACING.*",
    )

    private var inChickenRace = false

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEndermanTeleportAnimation(event: EndermanTeleportAnimationEvent) {
        if (!SkyHanniMod.feature.combat.mobs.endermanTeleportationHider) return
        event.cancel()
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onActionBarUpdate(event: ActionBarUpdateEvent) {
        inChickenRace = IslandType.WINTER.isInIsland() && chickenRacePattern.matches(event.actionBar)
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onParticle(event: ParticleEvent) {
        if (!SkyHanniMod.feature.misc.hideExplosions) return
        if (inChickenRace) return

        when (event.type) {
            ParticleTypes.EXPLOSION,
            ParticleTypes.EXPLOSION_EMITTER,
            ParticleTypes.POOF,
            -> event.cancel()

            else -> return
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onRenderBlockOverlay(event: BlockOverlayRenderEvent) {
        if (!SkyHanniMod.feature.misc.hideFireOverlay) return

        if (event.overlayType == OverlayType.FIRE) {
            event.cancel()
        }
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(2, "mobs", "combat.mobs")
    }
}
