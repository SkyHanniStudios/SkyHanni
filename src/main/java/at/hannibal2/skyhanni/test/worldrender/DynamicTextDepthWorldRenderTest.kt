package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText

@SkyHanniModule(devOnly = true)
object DynamicTextDepthWorldRenderTest : WorldRenderTest("dynamic_text_depth") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawDynamicText(position.origin, "Depth-tested text", 1.5, seeThroughBlocks = false)
    }
}

@SkyHanniModule(devOnly = true)
object DynamicTextThroughWallsWorldRenderTest : WorldRenderTest("dynamic_text_through_walls") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawDynamicText(position.origin, "See-through text", 1.5, seeThroughBlocks = true)
    }
}
