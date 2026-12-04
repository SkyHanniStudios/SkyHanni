package at.hannibal2.skyhanni.mixins.hooks
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import at.hannibal2.skyhanni.utils.render.item.SkyHanniGuiItemRenderState
import at.hannibal2.skyhanni.utils.render.item.SkyHanniItemRenderCoordinator
import at.hannibal2.skyhanni.utils.render.item.SkyHanniPipCoordinatorRenderer
import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import com.mojang.blaze3d.pipeline.RenderPipeline
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.state.gui.BlitRenderState
import net.minecraft.client.renderer.state.gui.GuiElementRenderState
import net.minecraft.client.renderer.state.gui.GuiRenderState
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState

//? if < 26.2 {
/*import net.minecraft.client.renderer.MultiBufferSource
*///?}

object GuiRendererHook {
    fun replaceTranslucentBlitPipeline(state: GuiElementRenderState, original: Operation<RenderPipeline>): RenderPipeline {
        if (state is BlitRenderState) {
            val alpha = (state.color() ushr 24) and 0xFF
            if (alpha in 1..254) return SkyHanniRenderPipeline.GUI_TEXTURED_TRANSLUCENT.invoke()
        }

        return original.call(state)
    }

    fun preRenderAtlas(
        pictureInPictureRenderers: Map<Class<out PictureInPictureRenderState>, PictureInPictureRenderer<*>>,
        //? if < 26.2
        //bufferSource: MultiBufferSource.BufferSource,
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
            //? if < 26.2
            //bufferSource,
            featureRenderDispatcher,
            frameNumber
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
