package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.utils.render.item.SkyHanniItemRenderCoordinator
import at.hannibal2.skyhanni.utils.render.uniforms.SkyHanniShapeData
import com.mojang.renderpearl.api.commands.RenderPass

object GuiRendererHook {
    @JvmStatic
    fun endFrame() {
        SkyHanniItemRenderCoordinator.endFrame()
        SkyHanniShapeData.endFrame()
    }

    @JvmStatic
    fun bindUniforms(renderPass: RenderPass) {
        SkyHanniShapeData.bind(renderPass)
    }

    @JvmStatic
    fun uploadShapeData() = SkyHanniShapeData.upload()
}
