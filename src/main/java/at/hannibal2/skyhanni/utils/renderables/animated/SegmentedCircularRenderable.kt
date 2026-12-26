package at.hannibal2.skyhanni.utils.renderables.animated

import at.hannibal2.skyhanni.utils.RenderUtils
import at.hannibal2.skyhanni.utils.render.ShaderRenderUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.CircularRenderable
import io.github.notenoughupdates.moulconfig.ChromaColour

class SegmentedCircularRenderable private constructor(
    radius: Int,
    private val colors: List<ChromaColour>,
    private val smoothness: Float = 1f,
    private val startAngle: Float = 90f,
    horizontalAlignment: RenderUtils.HorizontalAlignment =
        RenderUtils.HorizontalAlignment.CENTER,
    verticalAlignment: RenderUtils.VerticalAlignment =
        RenderUtils.VerticalAlignment.CENTER,
) : CircularRenderable(
    colors.first(),
    radius,
    smoothness,
    100.0,
    colors.last(),
    horizontalAlignment,
    verticalAlignment,
) {

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        ShaderRenderUtils.drawSegmentedCircularGradient(
            x = mouseOffsetX,
            y = mouseOffsetY,
            radius = radius,
            colors = colors,
            smoothness = smoothness,
            startAngle = startAngle,
        )
    }

    companion object {
        fun Renderable.Companion.segmentedCircular(
            radius: Int,
            colors: List<ChromaColour>,
            smoothness: Float = 1f,
            startAngle: Float = 90f,
            horizontalAlignment: RenderUtils.HorizontalAlignment =
                RenderUtils.HorizontalAlignment.CENTER,
            verticalAlignment: RenderUtils.VerticalAlignment =
                RenderUtils.VerticalAlignment.CENTER,
        ): Renderable {
            require(colors.isNotEmpty())

            return SegmentedCircularRenderable(
                radius,
                colors,
                smoothness,
                startAngle,
                horizontalAlignment,
                verticalAlignment,
            )
        }
    }
}
