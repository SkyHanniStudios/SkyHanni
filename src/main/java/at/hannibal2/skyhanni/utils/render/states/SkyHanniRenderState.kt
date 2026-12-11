package at.hannibal2.skyhanni.utils.render.states

import at.hannibal2.skyhanni.utils.render.SkyHanniRenderPipeline
import net.minecraft.client.renderer.state.gui.GuiElementRenderState

abstract class SkyHanniRenderState : GuiElementRenderState {
    abstract fun skyhanniRenderPipeline(): SkyHanniRenderPipeline

    final override fun pipeline() =
        //? if >= 26.4
        skyhanniRenderPipeline().guiPipeline
        //? else
        //skyhanniRenderPipeline().invoke()
}
