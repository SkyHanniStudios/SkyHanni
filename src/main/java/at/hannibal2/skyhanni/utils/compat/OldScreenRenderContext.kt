package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.utils.compat.ScreenPreviewCompat.extractPreview
import net.minecraft.client.Minecraft

class OldScreenRenderContext(private val oldScreen: SkyHanniGuiContainer?) {

    private val window get() = Minecraft.getInstance().window

    private val SkyHanniGuiContainer.scaleX get() = window.guiScaledWidth.toFloat() / width
    private val SkyHanniGuiContainer.scaleY get() = window.guiScaledHeight.toFloat() / height
    private val SkyHanniGuiContainer.scaleFactor get() = ((window.width + width - 1) / width).coerceAtLeast(1)

    fun render() = oldScreen?.let { screen ->
        val [mouseX, mouseY] = screen.withMetrics { GuiScreenUtils.mousePos }
        screen.withScale {
            screen.extractPreview(mouseX, mouseY)
        }
    }

    fun <T> withMetrics(action: () -> T): T = oldScreen?.withMetrics(action) ?: action()

    fun <T> withRenderTransform(action: () -> T): T = oldScreen?.let { screen ->
        screen.withMetrics {
            screen.withScale(action)
        }
    } ?: action()

    private fun <T> SkyHanniGuiContainer.withScale(action: () -> T): T = DrawContextUtils.pushPopResult {
        DrawContextUtils.scale(scaleX, scaleY)
        action()
    }

    private fun <T> SkyHanniGuiContainer.withMetrics(action: () -> T): T = GuiScreenUtils.withScreenMetricsOverride(
        width,
        height,
        scaleFactor,
        action,
    )
}
