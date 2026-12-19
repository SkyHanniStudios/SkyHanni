@file:Suppress("NoEmptyFile")

package at.hannibal2.skyhanni.utils.compat

//? if < 26.4 {
/*import net.minecraft.client.Minecraft

object ScreenPreviewCompat {
    fun SkyHanniGuiContainer.extractPreview(mouseX: Int, mouseY: Int) = with(DrawContextUtils.drawContext) {
        val partialTicks = Minecraft.getInstance().deltaTracker.gameTimeDeltaTicks
        extractBackground(this, mouseX, mouseY, partialTicks)
        extractRenderState(this, mouseX, mouseY, partialTicks)
    }
}*/
//? }
