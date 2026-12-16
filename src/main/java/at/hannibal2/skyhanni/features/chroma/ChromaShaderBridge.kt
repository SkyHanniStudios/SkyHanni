package at.hannibal2.skyhanni.features.chroma

import at.hannibal2.skyhanni.SkyHanniMod
import com.mojang.serialization.MapCodec
import me.owdding.chroma.ChromaCodecEntrypoint
import me.owdding.chroma.gradient.PipelineResult
import me.owdding.chroma.gradient.TextShader
import net.minecraft.client.gui.Font
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.util.ExtraCodecs

data object ChromaShaderBridge : TextShader, ChromaCodecEntrypoint {
    override val id: Identifier = SkyHanniMod.id("chroma")
    val shaderOrNull get() = if (ChromaManager.isEnabled()) ChromaManager.gradientShader else null

    // TODO: use RenderPipelines.text in 26.4
    //? if >= 26.3 {
    private val defaultPipelineGetter: (Font.DisplayMode?, Boolean) -> PipelineResult = { mode, grayscale ->
        when (mode) {
            null if grayscale -> RenderPipelines.GUI_TEXT_GRAYSCALE to null
            null -> RenderPipelines.GUI_TEXT to null
            NORMAL if grayscale -> RenderPipelines.TEXT_GRAYSCALE to RenderPipelines.OIT_TEXT_GRAYSCALE
            NORMAL -> RenderPipelines.TEXT to RenderPipelines.OIT_TEXT
            POLYGON_OFFSET if grayscale ->
                RenderPipelines.TEXT_GRAYSCALE_POLYGON_OFFSET to RenderPipelines.OIT_TEXT_GRAYSCALE_POLYGON_OFFSET
            POLYGON_OFFSET -> RenderPipelines.TEXT_POLYGON_OFFSET to RenderPipelines.OIT_TEXT_POLYGON_OFFSET
            SEE_THROUGH if grayscale -> RenderPipelines.TEXT_GRAYSCALE_SEE_THROUGH to null
            SEE_THROUGH -> RenderPipelines.TEXT_SEE_THROUGH to null
        }
    }
    //?} else {
    /*private val defaultPipelineGetter: (Font.DisplayMode?, Boolean) -> PipelineResult = { mode, grayscale ->
        when (mode) {
            null if grayscale -> RenderPipelines.GUI_TEXT_GRAYSCALE
            null -> RenderPipelines.GUI_TEXT
            NORMAL if grayscale -> RenderPipelines.TEXT_GRAYSCALE
            NORMAL -> RenderPipelines.TEXT
            POLYGON_OFFSET if grayscale -> RenderPipelines.TEXT_GRAYSCALE_POLYGON_OFFSET
            POLYGON_OFFSET -> RenderPipelines.TEXT_POLYGON_OFFSET
            SEE_THROUGH if grayscale -> RenderPipelines.TEXT_GRAYSCALE_SEE_THROUGH
            SEE_THROUGH -> RenderPipelines.TEXT_SEE_THROUGH
        }
    }
    *///?}

    override val pipeline: (Font.DisplayMode?, Boolean) -> PipelineResult
        get() = shaderOrNull?.pipeline ?: defaultPipelineGetter
    override val codec: MapCodec<ChromaShaderBridge> = MapCodec.unit { ChromaShaderBridge }

    override val useWhite: Boolean get() = shaderOrNull?.useWhite ?: false

    override fun registerTextShaderCodecs(idMapper: ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<out TextShader>>) {
        idMapper.put(id, codec)
    }
}
