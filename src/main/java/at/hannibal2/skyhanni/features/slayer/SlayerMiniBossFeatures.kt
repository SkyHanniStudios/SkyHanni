package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.combat.CocoonSpawnEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.canBeSeen
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair
import net.minecraft.world.entity.Entity

@SkyHanniModule
object SlayerMiniBossFeatures {

    private val config get() = SlayerApi.config
    private val miniBosses = mutableSetOf<Mob>()
    private val cocoons = mutableSetOf<Entity>()

    init {
        SlayerMiniBossType.entries.forEach { it.pattern }
    }

    @HandleEvent
    fun onMobSpawn(event: MobEvent.Spawn.SkyblockMob) {
        val mob = event.mob
        if (!SlayerMiniBossType.isMiniboss(mob.name)) return
        miniBosses += mob
        // TODO config option for color
        if (config.slayerMinibossHighlight) mob.highlight(LorenzColor.AQUA.toColor())
    }

    @HandleEvent
    fun onMobDespawn(event: MobEvent.DeSpawn.SkyblockMob) {
        miniBosses -= event.mob
    }

    @HandleEvent
    fun onCocoonSpawn(event: CocoonSpawnEvent) {
        val cocoon = event.cocoonMob
        if (!SlayerMiniBossType.isMiniboss(cocoon.mob.name)) return
        cocoons += cocoon.cocoonEntity
        RenderLivingEntityHelper.setEntityColor(cocoon.cocoonEntity, LorenzColor.AQUA.toColor()) {
            config.slayerMinibossHighlight
        }
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<Entity>) {
        cocoons -= event.entity
        miniBosses.removeIf { it.baseEntity == event.entity }
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!SlayerApi.isInAnyArea) return
        if (!config.slayerMinibossLine) return
        for (mob in miniBosses) {
            if (!mob.baseEntity.canBeSeen(10)) continue
            event.drawLineToCrosshair(
                mob.baseEntity.getLorenzVec().up(),
                LorenzColor.AQUA.toChromaColor(),
                config.slayerMinibossLineWidth,
                true,
            )
        }
        for (mob in cocoons) {
            if (!mob.canBeSeen(10)) continue
            event.drawLineToCrosshair(
                mob.getLorenzVec().up(),
                LorenzColor.AQUA.toChromaColor(),
                config.slayerMinibossLineWidth,
                true,
            )
        }
    }
}
