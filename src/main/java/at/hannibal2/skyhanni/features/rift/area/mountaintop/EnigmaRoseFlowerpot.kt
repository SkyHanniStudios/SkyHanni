package at.hannibal2.skyhanni.features.rift.area.mountaintop

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LocationUtils.isPlayerInside
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.phys.AABB

@SkyHanniModule
object EnigmaRoseFlowerpot {
    private val config get() = SkyHanniMod.feature.rift.area.mountaintop

    private val area = AABB(25.0, 165.0, 90.0, 52.0, 185.0, 120.0)
    private val dropLocation = LorenzVec(40, 161, 116)
    private var inArea = false

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onEntityMove(event: EntityMoveEvent<LocalPlayer>) {
        inArea = area.isPlayerInside()
    }

    @HandleEvent
    private fun onWorldChange() {
        inArea = false
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled() || !inArea) return

        event.drawWaypointFilled(dropLocation, LorenzColor.WHITE.toColor(), beacon = true)
        event.drawDynamicText(dropLocation, "Drop", 1.5)
    }

    private fun isEnabled() = IslandType.THE_RIFT.isInIsland() && config.enigmaRoseFlowerpot
}
