package at.hannibal2.skyhanni.utils.render

import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.resources.Identifier
import net.minecraft.util.Util

object SkyHanniRenderLayers {
    private val FILLED = SkyHanniRenderPipeline.FILLED.createRenderType()

    private val FILLED_XRAY = SkyHanniRenderPipeline.FILLED_XRAY.createRenderType()

    private val TRIANGLES = SkyHanniRenderPipeline.TRIANGLES.createRenderType()

    private val TRIANGLES_XRAY = SkyHanniRenderPipeline.TRIANGLES_XRAY.createRenderType()

    private val TRIANGLE_FAN = SkyHanniRenderPipeline.TRIANGLE_FAN.createRenderType()

    private val TRIANGLE_FAN_XRAY = SkyHanniRenderPipeline.TRIANGLE_FAN_XRAY.createRenderType()

    private val QUADS = SkyHanniRenderPipeline.QUADS.createRenderType()

    private val QUADS_XRAY = SkyHanniRenderPipeline.QUADS_XRAY.createRenderType()

    private val FILLED_OPAQUE = SkyHanniRenderPipeline.FILLED_OPAQUE.createRenderType()

    private val TRIANGLES_OPAQUE = SkyHanniRenderPipeline.TRIANGLES_OPAQUE.createRenderType()

    private val TRIANGLE_FAN_OPAQUE = SkyHanniRenderPipeline.TRIANGLE_FAN_OPAQUE.createRenderType()

    private val QUADS_OPAQUE = SkyHanniRenderPipeline.QUADS_OPAQUE.createRenderType()

    private val CHROMA_TEXTURED: java.util.function.Function<Identifier, RenderType> = Util.memoize { texture ->
        RenderType.create(
            "skyhanni_text_chroma",
            //~ if < 26.4 '::forStage)' -> '())'
            RenderSetup.builder(SkyHanniRenderPipeline.CHROMA_TEXT::forStage)
                .withTexture("Sampler0", texture)
                .createRenderSetup(),
        )
    }

    private val LINES = SkyHanniRenderPipeline.LINES.createRenderType {
        setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
    }

    private val LINES_XRAY = SkyHanniRenderPipeline.LINES_XRAY.createRenderType {
        setLayeringTransform(LayeringTransform.NO_LAYERING)
    }

    private inline fun SkyHanniRenderPipeline.createRenderType(
        crossinline configure: RenderSetup.RenderSetupBuilder.() -> Unit = {},
    ): RenderType {
        //~ if < 26.4 'this::forStage' -> 'invoke()'
        val setup = RenderSetup.builder(this::forStage).apply {
            //? if 26.3
            //oitPipelines()?.let(::setOitPipelines)
            configure()
        }.createRenderSetup()

        return RenderType.create(
            "skyhanni_${name.lowercase()}",
            setup,
        )
    }

    fun getFilled(throughWalls: Boolean, opaque: Boolean = false): RenderType = when {
        throughWalls -> FILLED_XRAY
        opaque -> FILLED_OPAQUE
        else -> FILLED
    }

    fun getTriangles(throughWalls: Boolean, opaque: Boolean = false): RenderType = when {
        throughWalls -> TRIANGLES_XRAY
        opaque -> TRIANGLES_OPAQUE
        else -> TRIANGLES
    }

    fun getTriangleFan(throughWalls: Boolean, opaque: Boolean = false): RenderType = when {
        throughWalls -> TRIANGLE_FAN_XRAY
        opaque -> TRIANGLE_FAN_OPAQUE
        else -> TRIANGLE_FAN
    }

    fun getQuads(throughWalls: Boolean, opaque: Boolean = false): RenderType = when {
        throughWalls -> QUADS_XRAY
        opaque -> QUADS_OPAQUE
        else -> QUADS
    }

    fun getLines(throughWalls: Boolean): RenderType {
        return if (throughWalls) LINES_XRAY else LINES
    }

    fun getChromaTexturedWithIdentifier(identifier: Identifier): RenderType? =
        CHROMA_TEXTURED.apply(identifier).takeUnless { worldTextUsesOit() }

    //~ if 26.2 'Minecraft.getInstance().options.improvedTransparency().get()' -> 'false'
    private fun worldTextUsesOit(): Boolean = Minecraft.getInstance().options.improvedTransparency().get()

    //~ if < 26.4 '.guiPipeline' -> '()'
    fun getChromaStandard() = SkyHanniRenderPipeline.CHROMA_STANDARD.guiPipeline
    //~ if < 26.4 '.guiPipeline' -> '()'
    fun getChromaTextured() = SkyHanniRenderPipeline.CHROMA_TEXT.guiPipeline
}
