package at.hannibal2.skyhanni.utils.render

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.compat.IrisCompat.IrisProgram
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.DEBUG_FILLED_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.GUI_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.LINES_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.MATRICES_PROJECTION_SNIPPET
//? if >= 26.3 {
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.OIT_DEBUG_FILLED_SNIPPET
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.OIT_LINES_SNIPPET
//?}
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.PosColorNormal
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.commonChromaUniforms
//? if >= 26.4
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipelineUtils.oitSnippet
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniChromaUniform
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniShapeData
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.renderpearl.api.pipeline.BindGroupLayout
import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
//? if >= 26.4 {
import com.mojang.renderpearl.api.pipeline.CompareOp
import com.mojang.renderpearl.api.pipeline.DepthStencilState
//?}
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.renderpearl.api.pipeline.UniformType
//? if >= 26.4
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.client.renderer.BindGroupLayouts
//? if 26.3
//import net.minecraft.client.renderer.oit.OitPipelineSet
//? if >= 26.4
import net.minecraft.client.renderer.oit.OitStage
import net.minecraft.client.renderer.pipeline.RenderPipelines
import java.util.Optional
//? if >= 26.4
import java.util.function.Supplier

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
        depthWrite = false,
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
        depthWrite = false,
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
        depthWrite = false,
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
        depthWrite = false,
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
        depthWrite = false,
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
        snippet = MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "standard_chroma",
        uniforms = commonChromaUniforms,
    ),
    CHROMA_TEXT(
        snippet = MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX_COLOR,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "textured_chroma",
        sampler = "Sampler0",
        uniforms = commonChromaUniforms,
        irisProgram = IrisProgram.TEXTURED,
    ),
    ROUNDED_RECT_DEFERRED(
        snippet = MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_rect_deferred",
        depthWrite = false,
        usesShapeData = true,
    ),
    ROUNDED_RECT_OUTLINE_DEFERRED(
        snippet = MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_rect_outline_deferred",
        depthWrite = false,
        usesShapeData = true,
    ),
    CIRCLE_DEFERRED(
        snippet = MATRICES_PROJECTION_SNIPPET,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "circle_deferred",
        depthWrite = false,
        usesShapeData = true,
    ),
    ROUNDED_TEXTURED_RECT_DEFERRED(
        snippet = MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION_TEX,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "rounded_texture_deferred",
        sampler = "Sampler0",
        depthWrite = false,
        irisProgram = IrisProgram.TEXTURED,
        usesShapeData = true,
    ),
    RADIAL_GRADIENT_CIRCLE_DEFERRED(
        snippet = MATRICES_PROJECTION_SNIPPET,
        vFormat = DefaultVertexFormat.POSITION,
        blend = BlendFunction.TRANSLUCENT,
        vertexShaderPath = "radial_gradient_circle_deferred",
        depthWrite = false,
        usesShapeData = true,
    ),
    GUI_TEXTURED_TRANSLUCENT(
        snippet = GUI_SNIPPET,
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
            withDepthStencilState(com.mojang.renderpearl.api.pipeline.DepthStencilState.DEFAULT)
        }
    }

    //? if < 26.4 {
    /*private val internalPipeline: RenderPipeline = RenderPipelines.register(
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
            }.build(),
    )*/
    //? } else {
    private val internalPipeline: RenderPipeline = RenderPipeline.builder(snippet)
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
        }.build()
    //? }
    //? if 26.3 {
    /*private val internalOitPipelines: OitPipelineSet? = oitSnippet?.let { oitBase ->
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
    fun oitPipelines(): OitPipelineSet? = internalOitPipelines*/
    //? }
    //? if >= 26.4 {
    private val internalOitPipelines: Map<OitStage, RenderPipeline> = oitSnippet?.let { oitBase ->
        OitStage.entries.associateWith { stage ->
            RenderPipeline.builder(oitBase, stage.oitSnippet())
                .withLocation(SkyHanniMod.id("${this.name.lowercase()}_oit_${stage.name.lowercase()}"))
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
                    withCull?.let(this::withCull)
                }.build()
        }
    }.orEmpty()
    val guiPipeline: GuiPipeline = GuiPipeline.of(Supplier { internalPipeline })
    fun forStage(stage: OitStage?): RenderPipeline? = if (stage == null) internalPipeline else internalOitPipelines[stage]
    //? }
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

    //? if < 26.4 {
    /*val LINES_SNIPPET = RenderPipelines.LINES_SNIPPET
    val DEBUG_FILLED_SNIPPET = RenderPipelines.DEBUG_FILLED_SNIPPET
    val GUI_SNIPPET = RenderPipelines.GUI_SNIPPET*/
    //? }
    //? if 26.3 {
    /*val OIT_LINES_SNIPPET = RenderPipelines.OIT_LINES_SNIPPET
    val OIT_DEBUG_FILLED_SNIPPET = RenderPipelines.OIT_DEBUG_FILLED_SNIPPET*/
    //? }
    //? if >= 26.4 {
    private fun linesBuilder() = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
        .withVertexShader("core/rendertype_lines")
        .withFragmentShader("core/rendertype_lines")
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
        .withPrimitiveTopology(PrimitiveTopology.LINES)
    private fun filledBuilder() = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET, MATRICES_PROJECTION_SNIPPET)
        .withVertexShader("core/position_color")
        .withFragmentShader("core/position_color")
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withCull(false)
    val OIT_LINES_SNIPPET: RenderPipeline.Snippet = linesBuilder().buildSnippet()
    val LINES_SNIPPET: RenderPipeline.Snippet = linesBuilder()
        .withDepthStencilState(DepthStencilState.DEFAULT)
        .buildSnippet()
    val OIT_DEBUG_FILLED_SNIPPET: RenderPipeline.Snippet = filledBuilder().buildSnippet()
    val DEBUG_FILLED_SNIPPET: RenderPipeline.Snippet = filledBuilder()
        .withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
        .buildSnippet()
    val GUI_SNIPPET: RenderPipeline.Snippet = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET, MATRICES_PROJECTION_SNIPPET)
        .withVertexShader("core/gui")
        .withFragmentShader("core/gui")
        .withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .buildSnippet()
    fun OitStage.oitSnippet(): RenderPipeline.Snippet = when (this) {
        OitStage.DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET
        OitStage.TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET
        OitStage.ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET
    }
    //? }

    val commonChromaUniforms = mapOf(SkyHanniChromaUniform.UNIFORM_NAME to UniformType.UNIFORM_BUFFER)
    val PosColorNormal: VertexFormat = DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH
}
