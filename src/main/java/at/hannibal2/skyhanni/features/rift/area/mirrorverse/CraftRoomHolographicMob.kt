package at.hannibal2.skyhanni.features.rift.area.mirrorverse

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.HolographicEntities
import at.hannibal2.skyhanni.utils.HolographicEntities.renderHolographicEntity
import at.hannibal2.skyhanni.utils.LocationUtils.isInside
import at.hannibal2.skyhanni.utils.LocationUtils.isPlayerInside
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.toLorenzVec
import net.minecraft.client.player.RemotePlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.monster.cubemob.Slime
import net.minecraft.world.entity.monster.spider.CaveSpider
import net.minecraft.world.entity.monster.zombie.Zombie
import net.minecraft.world.phys.AABB

// TODO fix looking at direction, slime size, helmet/skull of zombie
@SkyHanniModule
object CraftRoomHolographicMob {

    private val config get() = SkyHanniMod.feature.rift.area.mirrorverse.craftingRoom
    private val enabled get() = config.enabled && craftRoomArea.isPlayerInside()

    private val craftRoomArea = AABB(
        -108.0, 58.0, -106.0,
        -117.0, 51.0, -128.0,
    )

    private val holograms = mutableMapOf<Mob, HolographicEntities.HolographicEntity<out LivingEntity>>()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onMobSpawn(event: MobEvent.Spawn.SkyblockMob) {
        val mob = event.mob
        val entity = mob.baseEntity
        if (entity !is Zombie && entity !is Slime && entity !is CaveSpider) return
        val hologram = HolographicEntities.entityHoloBases[entity::class]?.instance(mob.getLorenzVec(), 0f) ?: return
        hologram.isChild = entity.isBaby
        holograms[mob] = hologram
    }

    @HandleEvent
    private fun onMobDeSpawn(event: MobEvent.DeSpawn.SkyblockMob) {
        holograms.remove(event.mob)
    }

    private fun Mob.display() = buildString {
        if (config.showName) append("§a$name ")
        if (config.showHealth) append("§c${health.roundTo(1)}♥")
    }.trim()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!enabled) return
        for ((mob, hologram) in holograms) {
            val location = mob.baseEntity.getPosition(event.partialTicks).toLorenzVec()
            if (!craftRoomArea.isInside(location)) continue
            val mirrored = location.mirror()
            hologram.moveTo(mirrored, 0f, isTeleport = true)
            event.renderHolographicEntity(hologram)
            event.drawString(mirrored.add(y = hologram.entity.eyeHeight + .5), mob.display())
        }
    }

    @HandleEvent(receiveCancelled = true, onlyOnIsland = IslandType.THE_RIFT)
    fun onPlayerRender(event: EntityRenderCheckEvent<RemotePlayer>) {
        if (!enabled || !config.hidePlayers) return
        event.cancel()
    }

    private const val WALL_Z = -116.5
    private fun LorenzVec.mirror(): LorenzVec {
        require(z <= WALL_Z) { "mirror() assumes z <= WALL_Z, z was ${z.roundTo(1)} instead" }
        val dist = WALL_Z - z
        return add(z = dist * 2)
    }
}
