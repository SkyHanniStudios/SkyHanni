package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.draw3DLine
import java.awt.Color

@SkyHanniModule(devOnly = true)
object LineThroughWallsWorldRenderTest : WorldRenderTest("line_through_walls") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.draw3DLine(position.origin, position.origin.add(y = 2.0), Color.MAGENTA, 3, depth = false)
    }
}
