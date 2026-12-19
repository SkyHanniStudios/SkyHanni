package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair
import java.awt.Color

@SkyHanniModule(devOnly = true)
object CrosshairLineWorldRenderTest : WorldRenderTest("crosshair_line") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawLineToCrosshair(position.origin, Color.ORANGE, 3, depth = false)
    }
}
