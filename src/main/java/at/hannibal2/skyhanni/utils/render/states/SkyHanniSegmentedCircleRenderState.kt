package at.hannibal2.skyhanni.utils.render.states

import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import net.minecraft.client.gui.navigation.ScreenRectangle

class SkyHanniSegmentedCircleRenderState(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    private val colors: List<FloatArray>,
    private val smoothness: Float,
    private val startAngle: Float,
    params: RoundedRenderStateParams,
    scissor: ScreenRectangle?,
) : AbstractSkyHanniRoundedShapeRenderState(
    x, y, width, height, params, scissor
) {

    init {
        require(colors.isNotEmpty())
    }

    override val padding = 5

    override fun pipeline() = SkyHanniRenderPipeline.SEGMENTED_CIRCLE_DEFERRED()

    override fun shapeParams(): FloatArray {
        val colorData = FloatArray(colors.size * 4)
        colors.forEachIndexed { index, color ->
            color.copyInto(colorData, destinationOffset = index * 4)
        }

        return roundedParams(smoothness) +
            floatArrayOf(startAngle, colors.size.toFloat(), 0f, 0f) +
            colorData
    }
}
