package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import java.awt.Color

@SkyHanniModule(devOnly = true)
object WaypointDepthWorldRenderTest : WorldRenderTest("waypoint_depth") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawWaypointFilled(position.origin, Color.RED)
    }
}

@SkyHanniModule(devOnly = true)
object WaypointThroughWallsWorldRenderTest : WorldRenderTest("waypoint_through_walls") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawWaypointFilled(position.origin, Color.RED, seeThroughBlocks = true)
    }
}

@SkyHanniModule(devOnly = true)
object WaypointBeaconWorldRenderTest : WorldRenderTest("waypoint_beacon") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawWaypointFilled(position.origin, Color.CYAN, beacon = true)
    }
}
