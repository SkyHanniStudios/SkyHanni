package at.hannibal2.skyhanni.utils.render.states

import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.navigation.ScreenRectangle
import net.minecraft.client.gui.render.TextureSetup
import net.minecraft.resources.Identifier

class SkyHanniRoundedTexturedRectRenderState(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    params: RoundedRenderStateParams,
    private val smoothness: Float,
    private val texture: Identifier,
    private val alpha: Float,
    scissor: ScreenRectangle?,
) : AbstractSkyHanniRoundedShapeRenderState(x, y, width, height, params, scissor) {

    override val padding = 5
    //~ if < 26.4 '.guiPipeline' -> '()'
    override fun pipeline() = SkyHanniRenderPipeline.ROUNDED_TEXTURED_RECT_DEFERRED.guiPipeline

    override fun shapeParams() = roundedParams(smoothness, alpha)

    override fun textureSetup(): TextureSetup {
        val fetchTexture = Minecraft.getInstance().textureManager.getTexture(texture)
        //~ if < 26.4 'textureView()' -> 'textureView'
        val view = fetchTexture.textureView()
        //~ if < 26.4 'sampler()' -> 'sampler'
        return TextureSetup.singleTexture(view, fetchTexture.sampler())
    }

    override fun writeVertex(vertex: VertexConsumer, u: Float, v: Float) {
        vertex.setUv(u, v)
    }
}
