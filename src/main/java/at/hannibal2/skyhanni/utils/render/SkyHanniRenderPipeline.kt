@file:Suppress("NoEmptyFile")

package at.hannibal2.skyhanni.utils.render

//? if < 26.4 {
/*import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.compat.IrisCompat.IrisProgram
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.DEBUG_FILLED_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.GUI_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.LINES_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET
//? if 26.3 {
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.OIT_DEBUG_FILLED_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.OIT_LINES_SNIPPET
//? }
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.PosColorNormal
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.commonChromaUniforms
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniChromaUniform
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniShapeData
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.UniformType
import net.minecraft.client.renderer.BindGroupLayouts
//? if 26.3
//import net.minecraft.client.renderer.oit.OitPipelineSet
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import java.util.Optional

typealias SkyHanniGuiPipeline = RenderPipeline

enum class SkyHanniRenderPipeline(
    snippet: RenderPipeline.Snippet,
    //? if >= 26.3
    oitSnippet: RenderPipeline.Snippet? = null,
    vFormat: VertexFormat = DefaultVertexFormat.POSITION_COLOR,
    vDrawMode: PrimitiveTopology = PrimitiveTopology.QUADS,
    blend: BlendFunction? = null,
    withCull: Boolean? = false,
    vertexShaderPath: String? = null,
    fragmentShaderPath: String? = vertexShaderPath,
    sampler: String? = null,
    uniforms: Map<String, UniformType> = emptyMap(),
    depthTest: Boolean = true,
    @Suppress("unused")
    val irisProgram: IrisProgram = BASIC,
    usesShapeData: Boolean = false,
    private val opaque: Boolean = false,
) {
    LINES(
        snippet = LINES_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_LINES_SNIPPET,
        vFormat = PosColorNormal,
        vDrawMode = PrimitiveTopology.LINES,
        //? if >= 26.3
        blend = BlendFunction.TRANSLUCENT,
        irisProgram = IrisProgram.LINES,
    ),
    LINES_XRAY(
        snippet = LINES_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_LINES_SNIPPET,
        vFormat = PosColorNormal,
        vDrawMode = PrimitiveTopology.LINES,
        //? if >= 26.3
        blend = BlendFunction.TRANSLUCENT,
        depthTest = false,
        irisProgram = IrisProgram.LINES,
    ),
    FILLED(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
    ),
    FILLED_XRAY(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
        depthTest = false,
    ),
    TRIANGLES(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
    ),
    TRIANGLES_XRAY(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
        depthTest = false,
    ),
    TRIANGLE_FAN(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
    ),
    TRIANGLE_FAN_XRAY(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
        depthTest = false,
    ),
    QUADS(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
    ),
    QUADS_XRAY(
        snippet = DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = OIT_DEBUG_FILLED_SNIPPET,
        depthTest = false,
    ),
    FILLED_OPAQUE(
        snippet = DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
        opaque = true,
    ),
    TRIANGLES_OPAQUE(
        snippet = DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
        opaque = true,
    ),
    TRIANGLE_FAN_OPAQUE(
        snippet = DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
        opaque = true,
    ),
    QUADS_OPAQUE(
        snippet = DEBUG_FILLED_SNIPPET,
        opaque = true,
    ),
    CHROMA_STANDARD(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "standard_chroma",
        uniforms = SkyHanniRenderPipelineUtils.commonChromaUniforms,
    ),
    CHROMA_TEXT(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "textured_chroma",
        sampler = "Sampler0",
        uniforms = SkyHanniRenderPipelineUtils.commonChromaUniforms,
        irisProgram = IrisProgram.TEXTURED,
    ),
    ROUNDED_RECT_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_rect_deferred",
        depthTest = false,
        usesShapeData = true,
    ),
    ROUNDED_RECT_OUTLINE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_rect_outline_deferred",
        depthTest = false,
        usesShapeData = true,
    ),
    CIRCLE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "circle_deferred",
        depthTest = false,
        usesShapeData = true,
    ),
    ROUNDED_TEXTURED_RECT_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_texture_deferred",
        sampler = "Sampler0",
        depthTest = false,
        irisProgram = IrisProgram.TEXTURED,
        usesShapeData = true,
    ),
    RADIAL_GRADIENT_CIRCLE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "radial_gradient_circle_deferred",
        depthTest = false,
        usesShapeData = true,
    ),
    GUI_TEXTURED_TRANSLUCENT(
        snippet = GUI_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "gui_textured_translucent",
        sampler = "Sampler0",
        depthTest = false,
        irisProgram = IrisProgram.TEXTURED,
    ),
    ;

    private fun RenderPipeline.Builder.configureCommon(
        vFormat: VertexFormat,
        vDrawMode: PrimitiveTopology,
        vertexShaderPath: String?,
        fragmentShaderPath: String?,
        sampler: String?,
        uniforms: Map<String, UniformType>,
        depthTest: Boolean,
        usesShapeData: Boolean,
    ): RenderPipeline.Builder = apply {
        //? if 26.2
        //withShaderDefine("NO_LAYOUT")
        withVertexBinding(0, vFormat)
        withPrimitiveTopology(vDrawMode)

        vertexShaderPath?.let { withVertexShader(SkyHanniMod.id(it)) }
        fragmentShaderPath?.let { withFragmentShader(SkyHanniMod.id(it)) }

        if (sampler != null || uniforms.isNotEmpty() || usesShapeData) {
            withBindGroupLayout(
                BindGroupLayout.builder().apply {
                    //~ if 26.2 'withUniform(it, COMBINED_IMAGE_SAMPLER)' -> 'withSampler(it)'
                    sampler?.let { this.withUniform(it, COMBINED_IMAGE_SAMPLER) }
                    uniforms.forEach(this::withUniform)
                    if (usesShapeData) {
                        withUniform(SkyHanniShapeData.UNIFORM_NAME, UniformType.TEXEL_BUFFER, SkyHanniShapeData.FORMAT)
                    }
                }.build(),
            )
        }

        if (!depthTest) {
            withDepthStencilState(Optional.empty())
        }
        if (opaque) {
            withColorTargetState(ColorTargetState.DEFAULT)
            withDepthStencilState(DepthStencilState.DEFAULT)
        }
    }

    private val common: RenderPipeline.Builder.() -> Unit = {
        configureCommon(vFormat, vDrawMode, vertexShaderPath, fragmentShaderPath, sampler, uniforms, depthTest, usesShapeData)
    }

    private val internalPipeline: RenderPipeline = RenderPipelines.register(
        RenderPipeline.builder(snippet)
            .withLocation(SkyHanniMod.id(this.name.lowercase()))
            .apply(common)
            .apply {
                // One or the other, never both
                blend?.let { withColorTargetState(ColorTargetState(it)) } ?: withCull?.let(this::withCull)
            }.build(),
    )

    //? if 26.3
    //private val oitBuilder = oitSnippet?.let { RenderPipeline.builder(it).apply(common).apply { withCull?.let(this::withCull) } }
    //? if 26.3
    //private val internalOitPipelines = oitBuilder?.let { RenderPipelines.register(OitPipelineSet.builder(name.lowercase(), it).build()) }
    //? if 26.3
    //fun oitPipelines(): OitPipelineSet? = internalOitPipelines

    val guiPipeline: SkyHanniGuiPipeline get() = internalPipeline

    fun createRenderType(
        typeName: String = "skyhanni_${name.lowercase()}",
        configure: RenderSetup.RenderSetupBuilder.() -> Unit = {},
    ): RenderType = RenderType.create(
        typeName,
        RenderSetup.builder(internalPipeline).apply {
            //? if 26.3
            //oitPipelines()?.let(::setOitPipelines)
            configure()
        }.createRenderSetup(),
    )

    operator fun invoke(): RenderPipeline = internalPipeline

    companion object {
        val GUI_TEXTURED: SkyHanniGuiPipeline = RenderPipelines.GUI_TEXTURED
    }
}

private object SkyHanniRenderPipelineUtils {
    val MATRICES_PROJECTION_SNIPPET = RenderPipeline.builder()
        //? if >= 26.3 {
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        //?} else
        //.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .buildSnippet()

    val LINES_SNIPPET = RenderPipelines.LINES_SNIPPET
    val DEBUG_FILLED_SNIPPET = RenderPipelines.DEBUG_FILLED_SNIPPET
    val GUI_SNIPPET = RenderPipelines.GUI_SNIPPET
    //? if 26.3
    //val OIT_LINES_SNIPPET = RenderPipelines.OIT_LINES_SNIPPET
    //? if 26.3
    //val OIT_DEBUG_FILLED_SNIPPET = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET

    val commonChromaUniforms = mapOf(SkyHanniChromaUniform.UNIFORM_NAME to UniformType.UNIFORM_BUFFER)
    val PosColorNormal: VertexFormat = DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH
}*/
//? }
