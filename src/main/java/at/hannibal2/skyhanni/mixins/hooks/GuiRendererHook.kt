package at.hannibal2.skyhanni.mixins.hooks
import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import at.hannibal2.skyhanni.utils.render.item.SkyHanniGuiItemRenderState
import at.hannibal2.skyhanni.utils.render.item.SkyHanniItemRenderCoordinator
import at.hannibal2.skyhanni.utils.render.item.SkyHanniPipCoordinatorRenderer
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniShapeData
import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.mojang.renderpearl.api.commands.RenderPass
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph.GlyphInstance
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GlyphRenderState
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState

object GuiRendererHook {
    fun prepareUniforms() {
        uploadShapeData()
    }

    fun uploadShapeData() = SkyHanniShapeData.upload()
    fun bindShapeData(renderPass: RenderPass) = SkyHanniShapeData.bind(renderPass)

    @JvmStatic
    fun endFrame() {
        SkyHanniShapeData.endFrame()
    }

    fun bindUniforms(renderPass: RenderPass) {
        bindShapeData(renderPass)
    }

    fun replacePipeline(state: GuiElementRenderState, original: Operation<RenderPipeline>): RenderPipeline {
        if (state is BlitRenderState) {
            val alpha = (state.color() ushr 24) and 0xFF
            if (alpha in 1..254) return SkyHanniRenderPipeline.GUI_TEXTURED_TRANSLUCENT.invoke()
        }

        return original.call(state)
    }

    fun preRenderAtlas(
        pictureInPictureRenderers: Map<Class<out PictureInPictureRenderState>, PictureInPictureRenderer<*>>,
        featureRenderDispatcher: FeatureRenderDispatcher,
        frameNumber: Int,
    ) {
        val renderer = pictureInPictureRenderers[SkyHanniGuiItemRenderState::class.java]
        if (renderer !is SkyHanniPipCoordinatorRenderer) return

        // Peek, do not consume. States are still needed for per-item blit submission.
        val states = renderer.peekPendingStates()
        if (states.isEmpty()) return

        SkyHanniItemRenderCoordinator.preRenderAtlas(
            states,
            featureRenderDispatcher,
            frameNumber,
        )
        renderer.clearPendingStates()
    }

    fun submitBlitForState(
        state: SkyHanniGuiItemRenderState,
        guiRenderState: GuiRenderState,
        frameNumber: Int,
    ) {
        SkyHanniItemRenderCoordinator.submitBlit(state, guiRenderState, frameNumber)
    }
}
