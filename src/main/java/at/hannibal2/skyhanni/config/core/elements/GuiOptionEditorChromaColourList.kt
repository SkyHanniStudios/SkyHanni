package at.hannibal2.skyhanni.config.core.elements

import at.hannibal2.skyhanni.config.ConfigEditorChromaColourList
import at.hannibal2.skyhanni.config.core.elements.Preset.Companion.getPrideShaderName
import at.hannibal2.skyhanni.config.features.chroma.ChromaColorSettings
import at.hannibal2.skyhanni.utils.StringUtils.firstLetterUppercase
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
import io.github.notenoughupdates.moulconfig.gui.component.ColorSelectComponent
import io.github.notenoughupdates.moulconfig.gui.component.TextComponent
import io.github.notenoughupdates.moulconfig.gui.editors.ComponentEditor
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption
import me.owdding.chroma.gradient.PrideShader
import me.owdding.chroma.gradient.withTextShader
import net.minecraft.network.chat.Component
import java.lang.reflect.ParameterizedType

@Suppress("AvoidBritishSpelling")
class GuiOptionEditorChromaColourList(option: ProcessedOption) : ComponentEditor(option) {
    private var draggingColorIndex = -1

    private val addButton by lazy {
        ButtonComponent(
            CenterComponent(TextComponent(StructuredText.of(" + "))),
            2,
            { updateColors { add(ChromaColour.fromStaticRGB(255, 255, 255, 255)) } },
        )
    }

    private val colorList = object : GuiComponent() {
        override fun getWidth() = 0

        override fun getHeight() =
            currentColors().size * ROW_HEIGHT + addButton.height + PRESET_TOP_PADDING + PRESET_BUTTON_SIZE + PRESET_BOTTOM_PADDING

        override fun render(context: GuiImmediateContext) {
            val colors = currentColors()
            renderColorRows(context, colors)
            val addY = colors.size * ROW_HEIGHT
            renderAddButton(context, addY)
            renderPresets(context, addY + addButton.height + PRESET_TOP_PADDING)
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
                        return addButton.mouseEvent(
                            mouseEvent,
                            context.translated(0, addY, addButton.width, addButton.height),
                        )
                    }
                    val presetsY = addY + addButton.height + PRESET_TOP_PADDING
                    if (context.mouseY in presetsY until presetsY + PRESET_BUTTON_SIZE) {
                        val presetIndex = presets.indices.firstOrNull { index ->
                            val centerX = presetX(index) + PRESET_BUTTON_SIZE / 2
                            val centerY = presetsY + PRESET_BUTTON_SIZE / 2
                            val dx = context.mouseX - centerX
                            val dy = context.mouseY - centerY
                            dx * dx + dy * dy <= PRESET_BUTTON_SIZE * PRESET_BUTTON_SIZE / 4
                        } ?: return false
                        updateColors {
                            clear()
                            addAll(
                                presets[presetIndex].getColors().map { color ->
                                    ChromaColour.fromStaticRGB(
                                        (color shr 16) and 0xFF,
                                        (color shr 8) and 0xFF,
                                        color and 0xFF,
                                        255,
                                    )
                                },
                            )
                        }
                        return true
                    }
                    return false
                }

                else -> return false
            }
        }
    }

    private val emptyComponent = object : GuiComponent() {
        override fun getWidth() = 0
        override fun getHeight() = 0
        override fun render(context: GuiImmediateContext) = Unit
    }

    private val delegate = wrapComponent(emptyComponent, colorList)

    init {
        val listType = option.type as? ParameterizedType
        require(
            listType != null &&
                listType.rawType == List::class.java &&
                listType.actualTypeArguments.contentEquals(arrayOf(ChromaColour::class.java))
        ) {
            "${ConfigEditorChromaColourList::class.simpleName} requires a List<ChromaColour> field: " +
                option.debugDeclarationLocation
        }
    }

    override fun getDelegate(): GuiComponent = delegate

    @Suppress("UNCHECKED_CAST")
    private fun currentColors(): List<ChromaColour> = option.get() as List<ChromaColour>

    private fun updateColors(update: MutableList<ChromaColour>.() -> Unit) {
        option.set(currentColors().toMutableList().apply(update))
    }

    private fun renderColorRows(context: GuiImmediateContext, colors: List<ChromaColour>) {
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
    }

    private fun renderAddButton(context: GuiImmediateContext, y: Int) {
        context.renderContext.pushMatrix()
        context.renderContext.translate(0f, y.toFloat())
        addButton.render(context.translated(0, y, addButton.width, addButton.height))
        context.renderContext.popMatrix()
    }

    private fun renderPresets(context: GuiImmediateContext, y: Int) {
        presets.forEachIndexed { index, preset ->
            renderPreset(context, preset.getColors(), presetX(index), y)

            val x = presetX(index)
            if (context.mouseX in x until x + PRESET_BUTTON_SIZE &&
                context.mouseY in y until y + PRESET_BUTTON_SIZE
            ) {
                context.renderContext.scheduleDrawTooltip(
                    context.mouseX,
                    context.mouseY,
                    listOf(preset.name),
                )
            }
        }
    }

    private fun renderPreset(context: GuiImmediateContext, colors: List<Int>, x: Int, y: Int) {
        val center = PRESET_BUTTON_SIZE / 2f
        val outerRadiusSquared = center * center
        val innerRadius = center - PRESET_BORDER_WIDTH
        val innerRadiusSquared = innerRadius * innerRadius
        for (pixelY in 0 until PRESET_BUTTON_SIZE) {
            var runStart = -1
            var runColor = 0
            for (pixelX in 0..PRESET_BUTTON_SIZE) {
                val dx = pixelX + 0.5f - center
                val dy = pixelY + 0.5f - center
                val distanceSquared = dx * dx + dy * dy
                val color = when {
                    pixelX == PRESET_BUTTON_SIZE || distanceSquared > outerRadiusSquared -> null
                    distanceSquared >= innerRadiusSquared -> PRESET_BORDER_COLOR
                    else -> {
                        val angle = (kotlin.math.atan2(dy, dx) + Math.PI * 2) % (Math.PI * 2)
                        val colorIndex = ((angle / (Math.PI * 2) * colors.size).toInt() + colors.size / 4) % colors.size
                        colors[colorIndex] or 0xFF000000.toInt()
                    }
                }
                if (color != runColor) {
                    if (runStart >= 0) {
                        context.renderContext.drawColoredRect(
                            (x + runStart).toFloat(),
                            (y + pixelY).toFloat(),
                            (x + pixelX).toFloat(),
                            (y + pixelY + 1).toFloat(),
                            runColor,
                        )
                    }
                    runStart = if (color == null) -1 else pixelX
                    if (color != null) runColor = color
                }
            }
        }
    }

    private fun presetX(index: Int): Int =
        PRESET_BUTTON_PADDING + index * (PRESET_BUTTON_SIZE + PRESET_BUTTON_GAP)

    private fun openColorPicker(index: Int, color: ChromaColour, context: GuiImmediateContext) {
        val picker = ColorSelectComponent(
            0,
            0,
            color.toLegacyString(),
            { value ->
                val argb = ChromaColour.specialToSimpleRGB(value)
                val updatedColor = ChromaColour.fromStaticRGB(
                    (argb shr 16) and 0xFF,
                    (argb shr 8) and 0xFF,
                    argb and 0xFF,
                    (argb shr 24) and 0xFF,
                )
                updateColors { if (index in indices) set(index, updatedColor) }
            },
            ::closeOverlay,
        )
        val x = context.absoluteMouseX.coerceIn(0, IMinecraft.INSTANCE.scaledWidth - picker.width)
        val y = context.absoluteMouseY.coerceIn(0, IMinecraft.INSTANCE.scaledHeight - picker.height)
        openOverlay(picker, x, y)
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
        const val PRESET_BUTTON_SIZE = 16
        const val PRESET_BORDER_WIDTH = 1.5f
        const val PRESET_BORDER_COLOR = 0xFF303030.toInt()
        const val PRESET_BUTTON_PADDING = 4
        const val PRESET_BUTTON_GAP = 4
        const val PRESET_TOP_PADDING = 5
        const val PRESET_BOTTOM_PADDING = 4

        val presets: List<Preset> =
            PrideShader.entries.map {
                Preset(getPrideShaderName(it), { it.getColors() })
            }.toList()
    }
}

private data class Preset(val name: StructuredText, private val colors: () -> List<Int>) {
    fun getColors(): List<Int> = colors()

    companion object {
        fun getPrideShaderName(prideShader: PrideShader): StructuredText {
            val name = prideShader.name.replace('_', ' ').firstLetterUppercase()
            return IMinecraft.INSTANCE.createStructuredTextInternal(
                Component.literal(name).withTextShader(prideShader)
            )!!
        }
    }
}
