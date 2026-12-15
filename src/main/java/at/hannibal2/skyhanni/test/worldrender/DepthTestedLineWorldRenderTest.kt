package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.draw3DLine
import java.awt.Color

@SkyHanniModule(devOnly = true)
object DepthTestedLineWorldRenderTest : WorldRenderTest("line_depth") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.draw3DLine(position.origin, position.origin.add(y = 2.0), Color.GREEN, 3, depth = true)
    }
}
