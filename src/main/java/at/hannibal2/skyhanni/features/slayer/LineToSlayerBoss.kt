package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.generic.lineconfigs.slayer.LineToSlayer
import at.hannibal2.skyhanni.data.SlayerApi
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.data.mob.Mob.Companion.belongsToPlayer
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.canBeSeen
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair

@SkyHanniModule
object LineToSlayerBoss {

    private val bosses = mutableSetOf<Mob>()

    private enum class Bosses(
        val config: () -> LineToSlayer,
        val slayerType: SlayerType,
    ) {
        TARANTULA({ config.spider.lineToBoss }, SlayerType.TARANTULA),
        ENDERMAN({ config.endermen.lineToBoss }, SlayerType.VOID),
        ;

        companion object {
            fun getByType(slayerType: SlayerType?) = entries.firstOrNull {
                it.slayerType == slayerType
            }

            private val config get() = SlayerApi.config
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onMobSpawn(event: MobEvent.Spawn.SkyblockMob) {
        val mob = event.mob
        if (!bossIsAnyType(SlayerType.getByName(mob.name))) return
        if (!mob.belongsToPlayer()) return
        bosses += mob
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onMobDespawn(event: MobEvent.DeSpawn.SkyblockMob) {
        bosses -= event.mob
    }

    @HandleEvent
    private fun onWorldChange() = bosses.clear()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!SlayerApi.isInAnyArea || !anyConfigEnabled()) return
        val seenMobs = bosses.filter { it.baseEntity.canBeSeen(30) && it.isAlive }
        seenMobs.forEach { mob ->
            val config = Bosses.getByType(SlayerType.getByName(mob.name))?.config()
            if (config != null) {
                if (config.showLine) {
                    event.drawLineToCrosshair(
                        mob.baseEntity.getLorenzVec().up(),
                        config.color,
                        config.lineWidth,
                        true,
                    )
                }
            }
        }
    }

    private fun anyConfigEnabled(): Boolean = Bosses.entries.any { it.config().showLine }

    private fun bossIsAnyType(slayerType: SlayerType?): Boolean = Bosses.entries.any { it.slayerType == slayerType }
}
