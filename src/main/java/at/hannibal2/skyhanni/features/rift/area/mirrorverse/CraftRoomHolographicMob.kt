package at.hannibal2.skyhanni.features.rift.area.mirrorverse

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.HolographicEntities
import at.hannibal2.skyhanni.utils.HolographicEntities.renderHolographicEntity
import at.hannibal2.skyhanni.utils.LocationUtils.isInside
import at.hannibal2.skyhanni.utils.LocationUtils.isPlayerInside
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.compat.EntityCompat.findHealthReal
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.getPrevLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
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

    private val mobs = mutableSetOf<LivingEntity>()
    private var holograms = emptyMap<LivingEntity, Pair<HolographicEntities.HolographicEntity<out LivingEntity>, String>>()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<LivingEntity>) {
        val entity = event.entity
        if (entity is Zombie || entity is Slime || entity is CaveSpider) mobs.add(entity)
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<LivingEntity>) {
        mobs.remove(event.entity)
    }

    @HandleEvent
    private fun onWorldChange() {
        mobs.clear()
        holograms = emptyMap()
    }

    @OptIn(PollingHandler::class)
    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onTick() {
        if (!enabled) {
            holograms = emptyMap()
            return
        }

        holograms = buildMap {
            for (mob in mobs) {
                val location = mob.getLorenzVec()
                if (!craftRoomArea.isInside(location)) continue
                val hologram = holograms[mob]?.first ?: mob.createHologram() ?: continue
                hologram.moveTo(location.mirror(), 0f)
                put(mob, hologram to mob.display())
            }
        }
    }

    private fun LivingEntity.createHologram(): HolographicEntities.HolographicEntity<out LivingEntity>? {
        val hologram = HolographicEntities.entityHoloBases[this::class]?.instance(getPrevLorenzVec().mirror(), 0f)
        hologram?.isChild = isBaby
        return hologram
    }

    private fun LivingEntity.display() = buildString {
        if (config.showName) append("§a${displayName.formattedTextCompat()} ")
        if (config.showHealth) append("§c${findHealthReal().roundTo(1)}♥")
    }.trim()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!enabled) return
        for ([hologram, text] in holograms.values) {
            event.renderHolographicEntity(hologram)
            val location = hologram.interpolatedPosition(event.partialTicks)
            event.drawString(location.add(y = hologram.entity.eyeHeight + .5), text)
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
