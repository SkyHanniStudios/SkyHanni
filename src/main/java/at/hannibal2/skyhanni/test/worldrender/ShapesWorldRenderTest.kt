package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawCircleFilled
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawCylinderInWorld
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawPyramid
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawSphereInWorld
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawSphereWireframeInWorld
import java.awt.Color

@SkyHanniModule(devOnly = true)
object SphereWorldRenderTest : WorldRenderTest("sphere") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawSphereInWorld(Color.LIGHT_GRAY, position.origin.add(0.5, 0.5, 0.5), 1.0f)
    }
}

@SkyHanniModule(devOnly = true)
object WireframeSphereWorldRenderTest : WorldRenderTest("sphere_wireframe") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawSphereWireframeInWorld(Color.CYAN, position.origin.add(0.5, 0.5, 0.5), 1.0f)
    }
}

@SkyHanniModule(devOnly = true)
object CylinderWorldRenderTest : WorldRenderTest("cylinder") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val base = position.origin.add(0.5, 0.0, 0.5)
        event.drawCylinderInWorld(Color(80, 180, 255, 180), base, 1.0f, 2.0f)
    }
}

@SkyHanniModule(devOnly = true)
object PyramidWorldRenderTest : WorldRenderTest("pyramid") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val baseCenter = position.origin.add(0.5, 0.0, 0.5)
        event.drawPyramid(
            topPoint = baseCenter.add(y = 2.0),
            baseCenterPoint = baseCenter,
            baseEdgePoint = baseCenter.add(x = 1.0),
            color = Color(255, 180, 40, 200),
        )
    }
}

@SkyHanniModule(devOnly = true)
object FilledCircleWorldRenderTest : WorldRenderTest("filled_circle") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawCircleFilled(
            position.origin.x + 0.5,
            position.origin.y + 0.1,
            position.origin.z + 0.5,
            1.0,
            Color(80, 255, 120, 180),
        )
    }
}
