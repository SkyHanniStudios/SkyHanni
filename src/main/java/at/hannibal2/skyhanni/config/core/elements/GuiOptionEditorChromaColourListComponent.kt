package at.hannibal2.skyhanni.config.core.elements

import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.GuiTextures
import io.github.notenoughupdates.moulconfig.common.IMinecraft
import io.github.notenoughupdates.moulconfig.common.text.StructuredText
import io.github.notenoughupdates.moulconfig.gui.GuiComponent
import io.github.notenoughupdates.moulconfig.gui.GuiImmediateContext
import io.github.notenoughupdates.moulconfig.gui.MouseEvent
import io.github.notenoughupdates.moulconfig.gui.component.ButtonComponent
import io.github.notenoughupdates.moulconfig.gui.component.CenterComponent
import io.github.notenoughupdates.moulconfig.gui.component.TextComponent

@Suppress("AvoidBritishSpelling")
internal class GuiOptionEditorChromaColourListComponent(
    private val currentColors: () -> List<ChromaColour>,
    private val updateColors: (MutableList<ChromaColour>.() -> Unit) -> Unit,
    private val openColorPicker: (Int, ChromaColour, GuiImmediateContext) -> Unit,
) : GuiComponent() {
    private val addButton by lazy {
        ButtonComponent(
            CenterComponent(TextComponent(StructuredText.of(" + "))),
            2,
            { updateColors { add(ChromaColour.fromStaticRGB(255, 255, 255, 255)) } },
        )
    }

    override fun getWidth() = 0

    override fun getHeight() = currentColors().size * ROW_HEIGHT + addButton.height

    override fun render(context: GuiImmediateContext) {
        val colors = currentColors()
        colors.forEachIndexed { index, color ->
            val y = index * ROW_HEIGHT
            val argb = color.getEffectiveColourRGB()
            context.renderContext.drawColoredRect(0f, y.toFloat(), SWATCH_SIZE.toFloat(), (y + SWATCH_SIZE).toFloat(), argb)
            context.renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Color ${index + 1}: #${"%06X".format(argb and 0xFFFFFF)}"),
                SWATCH_SIZE + 8,
                y + 4,
                0xFFFFFFFF.toInt(),
                false,
            )
            context.renderContext.drawTexturedRect(
                GuiTextures.DELETE,
                (context.width - DELETE_SIZE - 2).toFloat(),
                (y + 3).toFloat(),
                DELETE_SIZE.toFloat(),
                DELETE_SIZE.toFloat(),
            )
        }

        val addY = colors.size * ROW_HEIGHT
        context.renderContext.pushMatrix()
        context.renderContext.translate(0f, addY.toFloat())
        addButton.render(context.translated(0, addY, addButton.width, addButton.height))
        context.renderContext.popMatrix()
    }

    override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
        val click = mouseEvent as? MouseEvent.Click ?: return false
        if (!click.mouseState || click.mouseButton != InputConstants.MOUSE_BUTTON_LEFT) return false

        val colors = currentColors()
        val row = context.mouseY / ROW_HEIGHT
        if (context.mouseY in 0 until colors.size * ROW_HEIGHT && row in colors.indices) {
            if (context.mouseX >= context.width - DELETE_SIZE - 4) {
                updateColors { removeAt(row) }
                return true
            }

            openColorPicker(row, colors[row], context)
            return true
        }

        val addY = colors.size * ROW_HEIGHT
        if (context.mouseY in addY until addY + addButton.height) {
            return addButton.mouseEvent(click, context.translated(0, addY, addButton.width, addButton.height))
        }
        return false
    }

    private companion object {
        const val ROW_HEIGHT = 20
        const val SWATCH_SIZE = 16
        const val DELETE_SIZE = 11
    }
}
