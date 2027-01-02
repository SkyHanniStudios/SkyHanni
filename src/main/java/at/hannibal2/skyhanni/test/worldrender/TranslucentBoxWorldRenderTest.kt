package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawFilledBoundingBox
import net.minecraft.world.phys.AABB
import java.awt.Color

@SkyHanniModule(devOnly = true)
object TranslucentBoxWorldRenderTest : WorldRenderTest("box_translucent") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val location = position.origin
        event.drawFilledBoundingBox(
            AABB(location.x, location.y, location.z, location.x + 1, location.y + 1, location.z + 1),
            Color(40, 100, 255, 100),
        )
    }
}
