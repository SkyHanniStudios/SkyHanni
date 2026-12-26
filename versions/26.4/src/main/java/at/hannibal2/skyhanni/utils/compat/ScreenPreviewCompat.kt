package at.hannibal2.skyhanni.utils.compat

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor

object ScreenPreviewCompat {
    fun SkyHanniGuiContainer.extractPreview(mouseX: Int, mouseY: Int) = with(DrawContextUtils.drawContext) {
        GuiGraphicsExtractor(Minecraft.getInstance(), guiRenderState, mouseX, mouseY).let { scaled ->
            scaled.pose().set(pose())
            extractBackground(scaled)
            extractRenderState(scaled)
        }
    }
}
