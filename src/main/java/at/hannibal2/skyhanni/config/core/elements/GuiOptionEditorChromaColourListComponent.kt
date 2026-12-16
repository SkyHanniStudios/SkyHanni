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
    private var draggingColorIndex = -1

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
            val handleColor = if (index == draggingColorIndex) DRAG_HANDLE_ACTIVE_COLOR else DRAG_HANDLE_COLOR
            repeat(HANDLE_LINE_COUNT) { line ->
                val lineY = y + HANDLE_TOP + line * HANDLE_LINE_SPACING
                context.renderContext.drawColoredRect(
                    HANDLE_LEFT.toFloat(),
                    lineY.toFloat(),
                    (HANDLE_LEFT + HANDLE_LINE_WIDTH).toFloat(),
                    (lineY + HANDLE_LINE_HEIGHT).toFloat(),
                    handleColor,
                )
            }
            val swatchX = HANDLE_WIDTH + HANDLE_GAP
            context.renderContext.drawColoredRect(
                swatchX.toFloat(),
                y.toFloat(),
                (swatchX + SWATCH_SIZE).toFloat(),
                (y + SWATCH_SIZE).toFloat(),
                argb,
            )
            context.renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Color ${index + 1}: #${"%06X".format(argb and 0xFFFFFF)}"),
                swatchX + SWATCH_SIZE + 8,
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
        val colors = currentColors()
        when (mouseEvent) {
            is MouseEvent.Move -> {
                if (draggingColorIndex < 0) return false
                if (!context.renderContext.isMouseButtonDown(IMinecraft.INSTANCE.getMouseConstants().left())) {
                    draggingColorIndex = -1
                    return true
                }

                if (draggingColorIndex !in colors.indices) {
                    draggingColorIndex = -1
                    return true
                }
                if (context.mouseY !in 0 until colors.size * ROW_HEIGHT) return true
                val targetIndex = (context.mouseY / ROW_HEIGHT).coerceIn(colors.indices)
                if (targetIndex != draggingColorIndex) {
                    val draggedColor = colors[draggingColorIndex]
                    updateColors {
                        removeAt(draggingColorIndex)
                        add(targetIndex, draggedColor)
                    }
                    draggingColorIndex = targetIndex
                }
                return true
            }

            is MouseEvent.Click -> {
                if (mouseEvent.mouseButton != InputConstants.MOUSE_BUTTON_LEFT) return false
                if (!mouseEvent.mouseState) {
                    val wasDragging = draggingColorIndex >= 0
                    draggingColorIndex = -1
                    return wasDragging
                }

                val row = context.mouseY / ROW_HEIGHT
                if (context.mouseY in 0 until colors.size * ROW_HEIGHT && row in colors.indices) {
                    if (context.mouseX in 0 until HANDLE_WIDTH) {
                        draggingColorIndex = row
                        return true
                    }
                    if (context.mouseX >= context.width - DELETE_SIZE - 4) {
                        updateColors { removeAt(row) }
                        return true
                    }

                    openColorPicker(row, colors[row], context)
                    return true
                }

                val addY = colors.size * ROW_HEIGHT
                if (context.mouseY in addY until addY + addButton.height) {
                    return addButton.mouseEvent(mouseEvent, context.translated(0, addY, addButton.width, addButton.height))
                }
                return false
            }

            else -> return false
        }
    }

    private companion object {
        const val ROW_HEIGHT = 20
        const val SWATCH_SIZE = 16
        const val DELETE_SIZE = 11
        const val HANDLE_WIDTH = 12
        const val HANDLE_GAP = 4
        const val HANDLE_LEFT = 2
        const val HANDLE_TOP = 6
        const val HANDLE_LINE_COUNT = 3
        const val HANDLE_LINE_WIDTH = 7
        const val HANDLE_LINE_HEIGHT = 1
        const val HANDLE_LINE_SPACING = 3
        const val DRAG_HANDLE_COLOR = 0xFFAAAAAA.toInt()
        const val DRAG_HANDLE_ACTIVE_COLOR = 0xFFFFFFFF.toInt()
    }
}
