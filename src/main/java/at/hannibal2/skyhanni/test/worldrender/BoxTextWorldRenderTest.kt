package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawFilledBoundingBox
import net.minecraft.world.phys.AABB
import java.awt.Color

abstract class BoxTextWorldRenderTest(
    name: String,
    private val boxColor: Color,
    private val seeThroughBlocks: Boolean,
    private val textOffset: Double,
) : WorldRenderTest(name) {

    final override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val center = position.origin.add(0.0, 0.5, 0.0)
        event.drawFilledBoundingBox(
            AABB(
                center.x - 0.5, center.y - 0.5, center.z - 0.5,
                center.x + 0.5, center.y + 0.5, center.z + 0.5,
            ),
            boxColor,
        )
        event.drawDynamicText(
            center + position.forward * textOffset,
            "${if (seeThroughBlocks) "See-through" else "Depth-tested"} text",
            1.5,
            seeThroughBlocks = seeThroughBlocks,
        )
    }
}

@SkyHanniModule(devOnly = true)
object OpaqueDepthTestedTextInFrontOfBox : BoxTextWorldRenderTest(
    "opaque_depth_tested_text_in_front_box",
    Color.DARK_GRAY,
    seeThroughBlocks = false,
    textOffset = -2.0,
)

@SkyHanniModule(devOnly = true)
object OpaqueDepthTestedTextBehindBox : BoxTextWorldRenderTest(
    "opaque_depth_tested_text_behind_box",
    Color.DARK_GRAY,
    seeThroughBlocks = false,
    textOffset = 2.0,
)

@SkyHanniModule(devOnly = true)
object OpaqueSeeThroughTextInFrontOfBox : BoxTextWorldRenderTest(
    "opaque_see_through_text_in_front_box",
    Color.DARK_GRAY,
    seeThroughBlocks = true,
    textOffset = -2.0,
)

@SkyHanniModule(devOnly = true)
object OpaqueSeeThroughTextBehindBox : BoxTextWorldRenderTest(
    "opaque_see_through_text_behind_box",
    Color.DARK_GRAY,
    seeThroughBlocks = true,
    textOffset = 2.0,
)

@SkyHanniModule(devOnly = true)
object TranslucentDepthTestedTextInFrontOfBox : BoxTextWorldRenderTest(
    "translucent_depth_tested_text_in_front_box",
    Color(80, 140, 255, 110),
    seeThroughBlocks = false,
    textOffset = -2.0,
)

@SkyHanniModule(devOnly = true)
object TranslucentDepthTestedTextBehindBox : BoxTextWorldRenderTest(
    "translucent_depth_tested_text_behind_box",
    Color(80, 140, 255, 110),
    seeThroughBlocks = false,
    textOffset = 2.0,
)

@SkyHanniModule(devOnly = true)
object TranslucentSeeThroughTextInFrontOfBox : BoxTextWorldRenderTest(
    "translucent_see_through_text_in_front_box",
    Color(80, 140, 255, 110),
    seeThroughBlocks = true,
    textOffset = -2.0,
)

@SkyHanniModule(devOnly = true)
object TranslucentSeeThroughTextBehindBox : BoxTextWorldRenderTest(
    "translucent_see_through_text_behind_box",
    Color(80, 140, 255, 110),
    seeThroughBlocks = true,
    textOffset = 2.0,
)
