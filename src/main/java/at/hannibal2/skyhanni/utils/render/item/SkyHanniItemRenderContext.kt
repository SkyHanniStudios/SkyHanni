package at.hannibal2.skyhanni.utils.render.item

import com.mojang.blaze3d.ProjectionType
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.gui.render.GuiRenderer
import net.minecraft.client.renderer.Projection
import net.minecraft.client.renderer.ProjectionMatrixBuffer
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher

internal class SkyHanniItemRenderContext(
    val submitNodeStorage: SubmitNodeStorage,
    val featureRenderDispatcher: FeatureRenderDispatcher,
    private val projectionBuffer: ProjectionMatrixBuffer,
    val frameNumber: Int,
    val guiScale: Int,
) {
    fun pixelSizeOf(state: SkyHanniGuiItemRenderState): Int =
        (GuiRenderer.DEFAULT_ITEM_SIZE * guiScale * state.adjustedScale).toInt()

    fun setOrthoProjection(sizePixels: Int) {
        val size = sizePixels.toFloat()
        val bufferSlice = projectionBuffer.getBuffer(Projection().apply { setupOrtho(-1000f, 1000f, size, size, true) })
        RenderSystem.setProjectionMatrix(bufferSlice, ProjectionType.ORTHOGRAPHIC)
    }
}
