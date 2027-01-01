package at.hannibal2.skyhanni.features.nether

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.crimsonisle.SulphurSkitterBoxConfig
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.ServerBlockChangeEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.minecraft.ChunkLoadEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.LocationUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawFilledBoundingBox
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawHitbox
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.expandBlock
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

@SkyHanniModule
object SulphurSkitterBox {

    private val config get() = SkyHanniMod.feature.fishing.trophyFishing.sulphurSkitterBox
    private var spongeLocations = emptySet<LorenzVec>()
    private var closestSponge: LorenzVec? = null
    private var renderBox: AABB? = null
    private const val RADIUS = 4
    private const val MAX_SPONGE_DISTANCE = 15

    @HandleEvent
    private fun onConfigLoad() = config.enabled.onEnable(::updateClosestSponge)

    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    private fun onChunkLoad(event: ChunkLoadEvent) {
        spongeLocations += event.findBlocks { it.block == Blocks.SPONGE }.takeIfNotEmpty() ?: return
        updateClosestSponge()
    }

    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    private fun onServerBlockChange(event: ServerBlockChangeEvent) {
        val isSponge = event.newState.block == Blocks.SPONGE
        if (isSponge == event.location in spongeLocations) return
        DelayedRun.runOrNextTick {
            if (isSponge) spongeLocations += event.location else spongeLocations -= event.location
            updateClosestSponge()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    private fun onPlayerMove(event: EntityMoveEvent<LocalPlayer>) = updateClosestSponge()

    private fun updateClosestSponge() {
        if (!config.enabled.get()) return
        val location = spongeLocations.minByOrNull { it.distanceSqToPlayer() }
            ?.takeIf { it.distanceToPlayer() <= MAX_SPONGE_DISTANCE }
        if (location == closestSponge) return
        closestSponge = location
        renderBox = location?.let {
            val pos1 = it.add(-RADIUS, -RADIUS, -RADIUS)
            val pos2 = it.add(RADIUS + 1, RADIUS + 1, RADIUS + 1)
            pos1.axisAlignedTo(pos2).expandBlock()
        }
    }

    @HandleEvent
    fun onWorldChange() {
        spongeLocations = emptySet()
        closestSponge = null
        renderBox = null
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return
        val location = closestSponge ?: return
        if (location.distanceToPlayer() >= 50) return
        val axis = renderBox ?: return
        val color = config.boxColor
        when (config.boxType) {
            SulphurSkitterBoxConfig.BoxType.FULL -> {
                event.drawFilledBoundingBox(
                    axis,
                    color,
                )
            }

            SulphurSkitterBoxConfig.BoxType.WIREFRAME -> {
                event.drawHitbox(axis, color.toColor())
            }
        }
    }

    fun isEnabled() =
        IslandType.CRIMSON_ISLE.isInIsland() && config.enabled.get() && (!config.onlyWithRods || FishingApi.holdingLavaRod)

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(24, "crimsonIsle.sulphurSkitterBoxConfig", "fishing.trophyFishing.sulphurSkitterBox")
    }
}
