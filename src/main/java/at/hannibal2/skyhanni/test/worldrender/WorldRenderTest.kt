package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.utils.LorenzVec

data class WorldRenderTestPosition(
    val origin: LorenzVec,
    val forward: LorenzVec,
)

abstract class WorldRenderTest(
    val name: String,
    val distance: Double = 12.0,
) {
    abstract fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition)

    init {
        WorldRenderTestSuite.register(this)
    }
}
