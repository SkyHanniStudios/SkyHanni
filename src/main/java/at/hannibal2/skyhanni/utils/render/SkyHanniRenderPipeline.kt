package at.hannibal2.skyhanni.utils.render

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.compat.IrisCompat.IrisProgram
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniChromaUniform
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniShapeData
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.pipeline.UniformType
import com.mojang.renderpearl.api.vertex.VertexFormat
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.RenderPipelines
import java.util.Optional

//? if >= 26.3 {
import net.minecraft.client.renderer.oit.OitPipelineSet
//?}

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
    depthWrite: Boolean = true,
    @Suppress("unused")
    val irisProgram: IrisProgram = BASIC,
    private val opaque: Boolean = false,
    usesShapeData: Boolean = false,
) {
    LINES(
        snippet = RenderPipelines.LINES_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_LINES_SNIPPET,
        vFormat = SkyHanniRenderPipelineUtils.PosColorNormal,
        vDrawMode = PrimitiveTopology.LINES,
        //? if >= 26.3
        blend = BlendFunction.TRANSLUCENT,
        irisProgram = IrisProgram.LINES,
    ),
    LINES_XRAY(
        snippet = RenderPipelines.LINES_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_LINES_SNIPPET,
        vFormat = SkyHanniRenderPipelineUtils.PosColorNormal,
        vDrawMode = PrimitiveTopology.LINES,
        //? if >= 26.3
        blend = BlendFunction.TRANSLUCENT,
        depthWrite = false,
        irisProgram = IrisProgram.LINES,
    ),
    FILLED(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
    ),
    FILLED_XRAY(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
        depthWrite = false,
    ),
    TRIANGLES(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
    ),
    TRIANGLES_XRAY(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
        depthWrite = false,
    ),
    TRIANGLE_FAN(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
    ),
    TRIANGLE_FAN_XRAY(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
        depthWrite = false,
    ),
    QUADS(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
    ),
    QUADS_XRAY(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        //? if >= 26.3
        oitSnippet = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET,
        depthWrite = false,
    ),
    FILLED_OPAQUE(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_STRIP,
        opaque = true,
    ),
    TRIANGLES_OPAQUE(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLES,
        opaque = true,
    ),
    TRIANGLE_FAN_OPAQUE(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
        vDrawMode = PrimitiveTopology.TRIANGLE_FAN,
        opaque = true,
    ),
    QUADS_OPAQUE(
        snippet = RenderPipelines.DEBUG_FILLED_SNIPPET,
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
        uniforms = SkyHanniRenderPipelineUtils.shapeDataUniforms,
        depthWrite = false,
        usesShapeData = true,
    ),
    ROUNDED_RECT_OUTLINE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_rect_outline_deferred",
        uniforms = SkyHanniRenderPipelineUtils.shapeDataUniforms,
        depthWrite = false,
        usesShapeData = true,
    ),
    CIRCLE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "circle_deferred",
        uniforms = SkyHanniRenderPipelineUtils.shapeDataUniforms,
        depthWrite = false,
        usesShapeData = true,
    ),
    ROUNDED_TEXTURED_RECT_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_texture_deferred",
        sampler = "Sampler0",
        uniforms = SkyHanniRenderPipelineUtils.shapeDataUniforms,
        depthWrite = false,
        irisProgram = IrisProgram.TEXTURED,
        usesShapeData = true,
    ),
    RADIAL_GRADIENT_CIRCLE_DEFERRED(
        snippet = SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "radial_gradient_circle_deferred",
        uniforms = SkyHanniRenderPipelineUtils.shapeDataUniforms,
        depthWrite = false,
        usesShapeData = true,
    ),
    GUI_TEXTURED_TRANSLUCENT(
        snippet = RenderPipelines.GUI_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "gui_textured_translucent",
        sampler = "Sampler0",
        depthWrite = false,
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
        depthWrite: Boolean,
        usesShapeData: Boolean,
    ): RenderPipeline.Builder = apply {
        //? if 26.2
        //withShaderDefine("NO_LAYOUT")
        //? if >= 26.2 {
        withVertexBinding(0, vFormat)
        withPrimitiveTopology(vDrawMode)
        //?} else
        //withVertexFormat(vFormat, vDrawMode)

        vertexShaderPath?.let { withVertexShader(SkyHanniMod.id(it)) }
        fragmentShaderPath?.let { withFragmentShader(SkyHanniMod.id(it)) }

        //? if >= 26.2 {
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
        //?} else {
        /*sampler?.let(this::withSampler)
        uniforms.forEach(this::withUniform)
        *///?}

        if (!depthWrite) {
            withDepthStencilState(Optional.empty())
        }
        if (opaque) {
            withColorTargetState(ColorTargetState.DEFAULT)
            withDepthStencilState(DepthStencilState.DEFAULT)
        }
    }

    private val internalPipeline: RenderPipeline = RenderPipelines.register(
        RenderPipeline.builder(snippet)
            .withLocation(SkyHanniMod.id(this.name.lowercase()))
            .configureCommon(
                vFormat,
                vDrawMode,
                vertexShaderPath,
                fragmentShaderPath,
                sampler,
                uniforms,
                depthWrite,
                usesShapeData,
            ).apply {
                // One or the other, never both
                blend?.let { withColorTargetState(ColorTargetState(it)) } ?: withCull?.let(this::withCull)
                if (usesShapeData) {
                    withShaderDefine(SkyHanniShapeData.CAPACITY_DEFINE, SkyHanniShapeData.CAPACITY_VEC4S)
                }
            }.build(),
    )

    //? if >= 26.3 {
    private val internalOitPipelines: OitPipelineSet? = oitSnippet?.let { oitBase ->
        RenderPipelines.register(
            OitPipelineSet.builder(
                this.name.lowercase(),
                RenderPipeline.builder(oitBase).configureCommon(
                    vFormat,
                    vDrawMode,
                    vertexShaderPath,
                    fragmentShaderPath,
                    sampler,
                    uniforms,
                    depthWrite,
                    usesShapeData,
                ).apply {
                    withCull?.let(this::withCull)
                },
            ).build(),
        )
    }

    fun oitPipelines(): OitPipelineSet? = internalOitPipelines
    //?}

    operator fun invoke(): RenderPipeline = internalPipeline
}

private object SkyHanniRenderPipelineUtils {
    //? if >= 26.2 {
    val MATRICES_PROJECTION_SNIPPET = RenderPipeline.builder()
        //? if >= 26.3 {
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        //?} else
        //.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .buildSnippet()
    //?} else
    //val MATRICES_PROJECTION_SNIPPET = RenderPipelines.MATRICES_PROJECTION_SNIPPET

    val commonChromaUniforms = mapOf(SkyHanniChromaUniform.UNIFORM_NAME to UniformType.UNIFORM_BUFFER)
    val shapeDataUniforms = mapOf(SkyHanniShapeData.UNIFORM_NAME to UniformType.UNIFORM_BUFFER)
    val PosColorNormal: VertexFormat = DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH
}
