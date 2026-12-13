package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.BlockRenderType
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawColor
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawColorOrOutline

@SkyHanniModule(devOnly = true)
object ColorBlockWorldRenderTest : WorldRenderTest("color_block") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawColor(
            position.origin,
            LorenzColor.BLUE.toChromaColor(),
            alpha = 0.6f,
            seeThroughBlocks = false,
        )
    }
}

@SkyHanniModule(devOnly = true)
object ColorOutlineWorldRenderTest : WorldRenderTest("color_outline") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawColorOrOutline(
            position.origin,
            LorenzColor.LIGHT_PURPLE.toChromaColor(),
            width = 3,
            seeThroughBlocks = false,
            filled = BlockRenderType.OUTLINE,
        )
    }
}

@SkyHanniModule(devOnly = true)
object ColorFilledBlockWorldRenderTest : WorldRenderTest("color_filled_block") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        event.drawColorOrOutline(
            position.origin,
            LorenzColor.GREEN.toChromaColor(),
            alpha = 0.75f,
            seeThroughBlocks = true,
            filled = BlockRenderType.FULL,
        )
    }
}
