package at.hannibal2.skyhanni.config.core.elements

import at.hannibal2.skyhanni.config.ConfigEditorGradient
import at.hannibal2.skyhanni.config.features.chroma.GradientSettings
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.GuiTextures
import io.github.notenoughupdates.moulconfig.common.IMinecraft
import io.github.notenoughupdates.moulconfig.common.text.StructuredText
import io.github.notenoughupdates.moulconfig.gui.GuiComponent
import io.github.notenoughupdates.moulconfig.gui.GuiImmediateContext
import io.github.notenoughupdates.moulconfig.gui.KeyboardEvent
import io.github.notenoughupdates.moulconfig.gui.MouseEvent
import io.github.notenoughupdates.moulconfig.gui.component.ColorSelectComponent
import io.github.notenoughupdates.moulconfig.gui.component.SliderWithTextComponent
import io.github.notenoughupdates.moulconfig.gui.editors.ComponentEditor
import io.github.notenoughupdates.moulconfig.observer.GetSetter
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption
import me.owdding.chroma.gradient.util.GradientDirection

@Suppress("AvoidBritishSpelling")
class GuiOptionEditorGradient(option: ProcessedOption) : ComponentEditor(option) {
    private val directions = GradientDirection.entries

    private val sizeSlider = createSlider(
        minValue = SIZE_MIN,
        maxValue = SIZE_MAX,
        minStep = 1f,
        getValue = { it.size },
        update = { settings, value -> settings.copy(size = value) },
    )
    private val speedSlider = createSlider(
        minValue = SPEED_MIN,
        maxValue = SPEED_MAX,
        minStep = 0.1f,
        getValue = { it.speed },
        update = { settings, value -> settings.copy(speed = value) },
    )

    private val directionDropdown = object : GuiComponent() {
        override fun getWidth() = DIRECTION_WIDTH
        override fun getHeight() = directions.size * DIRECTION_OPTION_HEIGHT

        override fun render(context: GuiImmediateContext) {
            context.renderContext.drawDarkRect(0, 0, width, height, false)
            directions.forEachIndexed { index, direction ->
                context.renderContext.drawStringScaledMaxWidth(
                    StructuredText.of(direction.name),
                    IMinecraft.INSTANCE.defaultFontRenderer,
                    4,
                    index * DIRECTION_OPTION_HEIGHT + 3,
                    false,
                    width - 8,
                    if (direction == currentSettings().direction) 0xFFFFFFFF.toInt() else 0xFFA0A0A0.toInt(),
                )
            }
        }

        override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
            val click = mouseEvent as? MouseEvent.Click ?: return false
            if (!click.mouseState) return false
            if (click.mouseButton == InputConstants.MOUSE_BUTTON_LEFT && context.isHovered) {
                val index = context.mouseY / DIRECTION_OPTION_HEIGHT
                if (index in directions.indices) {
                    updateSettings { copy(direction = directions[index]) }
                }
            }
            closeOverlay()
            return true
        }
    }

    private val settingsComponent = object : GuiComponent() {
        override fun getWidth() = 0
        override fun getHeight() = SETTINGS_HEIGHT

        override fun render(context: GuiImmediateContext) {
            val renderContext = context.renderContext
            renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Size"),
                2,
                SIZE_ROW_Y + 4,
                0xFFFFFFFF.toInt(),
                false,
            )
            renderSlider(sizeSlider, context, SIZE_ROW_Y)

            renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Speed"),
                2,
                SPEED_ROW_Y + 4,
                0xFFFFFFFF.toInt(),
                false,
            )
            renderSlider(speedSlider, context, SPEED_ROW_Y)

            renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Direction"),
                2,
                DIRECTION_ROW_Y + 4,
                0xFFFFFFFF.toInt(),
                false,
            )
            renderContext.drawDarkRect(
                DIRECTION_X,
                DIRECTION_ROW_Y + 1,
                DIRECTION_X + DIRECTION_WIDTH,
                DIRECTION_ROW_Y + DIRECTION_ROW_HEIGHT,
                false,
            )
            renderContext.drawStringScaledMaxWidth(
                StructuredText.of(currentSettings().direction.name),
                IMinecraft.INSTANCE.defaultFontRenderer,
                DIRECTION_X + 4,
                DIRECTION_ROW_Y + 4,
                false,
                DIRECTION_WIDTH - 8,
                0xFFFFFFFF.toInt(),
            )
        }

        override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
            if (sizeSlider.mouseEvent(mouseEvent, context.translated(SLIDER_X, SIZE_ROW_Y, SLIDER_WIDTH, SLIDER_ROW_HEIGHT))) {
                return true
            }
            if (speedSlider.mouseEvent(mouseEvent, context.translated(SLIDER_X, SPEED_ROW_Y, SLIDER_WIDTH, SLIDER_ROW_HEIGHT))) {
                return true
            }

            val click = mouseEvent as? MouseEvent.Click ?: return false
            if (!click.mouseState || click.mouseButton != InputConstants.MOUSE_BUTTON_LEFT) return false
            if (context.mouseY !in DIRECTION_ROW_Y until DIRECTION_ROW_Y + DIRECTION_ROW_HEIGHT ||
                context.mouseX !in DIRECTION_X until DIRECTION_X + DIRECTION_WIDTH
            ) {
                return false
            }

            val x = (context.renderOffsetX + DIRECTION_X).coerceAtMost(
                IMinecraft.INSTANCE.scaledWidth - directionDropdown.width,
            )
            val y = (context.renderOffsetY + DIRECTION_ROW_Y).coerceAtMost(
                IMinecraft.INSTANCE.scaledHeight - directionDropdown.height,
            )
            openOverlay(directionDropdown, x, y)
            return true
        }

        override fun keyboardEvent(event: KeyboardEvent, context: GuiImmediateContext): Boolean {
            return sizeSlider.keyboardEvent(event, context.translated(SLIDER_X, SIZE_ROW_Y, SLIDER_WIDTH, SLIDER_ROW_HEIGHT)) ||
                speedSlider.keyboardEvent(event, context.translated(SLIDER_X, SPEED_ROW_Y, SLIDER_WIDTH, SLIDER_ROW_HEIGHT))
        }
    }

    private val colorListComponent = object : GuiComponent() {
        override fun getWidth() = 0

        override fun getHeight() = currentColors().size * ROW_HEIGHT + ADD_BUTTON_HEIGHT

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
            context.renderContext.drawTexturedRect(
                GuiTextures.BUTTON,
                0f,
                0f,
                ADD_BUTTON_WIDTH.toFloat(),
                ADD_BUTTON_HEIGHT.toFloat(),
            )
            context.renderContext.drawStringCenteredScaledMaxWidth(
                StructuredText.of(" + "),
                IMinecraft.INSTANCE.defaultFontRenderer,
                (ADD_BUTTON_WIDTH / 2).toFloat(),
                (ADD_BUTTON_HEIGHT / 2).toFloat(),
                false,
                ADD_BUTTON_WIDTH - 4,
                0xFFFFFFFF.toInt(),
            )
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
            if (context.mouseY in addY until addY + ADD_BUTTON_HEIGHT &&
                context.mouseX in 0 until ADD_BUTTON_WIDTH
            ) {
                updateColors { add(ChromaColour.fromStaticRGB(255, 255, 255, 255)) }
                return true
            }
            return false
        }
    }

    private val delegate = wrapComponent(settingsComponent, colorListComponent)

    init {
        require(option.get() is GradientSettings) {
            "${ConfigEditorGradient::class.simpleName} requires a GradientSettings field: ${option.debugDeclarationLocation}"
        }
    }

    override fun getDelegate(): GuiComponent = delegate

    private fun openColorPicker(index: Int, color: ChromaColour, context: GuiImmediateContext) {
        val picker = ColorSelectComponent(0, 0, color.toLegacyString(), { value ->
            val argb = ChromaColour.specialToSimpleRGB(value)
            val updatedColor = ChromaColour.fromStaticRGB(
                (argb shr 16) and 0xFF,
                (argb shr 8) and 0xFF,
                argb and 0xFF,
                (argb shr 24) and 0xFF,
            )
            updateColors { if (index in indices) set(index, updatedColor) }
        }, ::closeOverlay)
        val x = context.absoluteMouseX.coerceIn(0, IMinecraft.INSTANCE.scaledWidth - picker.width)
        val y = context.absoluteMouseY.coerceIn(0, IMinecraft.INSTANCE.scaledHeight - picker.height)
        openOverlay(picker, x, y)
    }

    private fun updateColors(update: MutableList<ChromaColour>.() -> Unit) {
        updateSettings { copy(colors = colors.toMutableList().apply(update)) }
    }

    private fun currentSettings(): GradientSettings = option.get() as GradientSettings

    private fun currentColors(): List<ChromaColour> = currentSettings().colors

    private fun updateSettings(update: GradientSettings.() -> GradientSettings) {
        option.set(currentSettings().update())
    }

    private fun createSlider(
        minValue: Float,
        maxValue: Float,
        minStep: Float,
        getValue: (GradientSettings) -> Float,
        update: (GradientSettings, Float) -> GradientSettings,
    ) = SliderWithTextComponent(
        object : GetSetter<Float> {
            override fun get(): Float = getValue(currentSettings())

            override fun set(newValue: Float) {
                updateSettings { update(this, newValue) }
            }
        },
        minValue,
        maxValue,
        minStep,
        SLIDER_WIDTH,
    )

    private fun renderSlider(slider: SliderWithTextComponent, context: GuiImmediateContext, y: Int) {
        context.renderContext.pushMatrix()
        context.renderContext.translate(SLIDER_X.toFloat(), y.toFloat())
        slider.render(context.translated(SLIDER_X, y, SLIDER_WIDTH, SLIDER_ROW_HEIGHT))
        context.renderContext.popMatrix()
    }

    private companion object {
        const val SIZE_MIN = 1f
        const val SIZE_MAX = 100f
        const val SPEED_MIN = 0f
        const val SPEED_MAX = 20f
        const val SLIDER_X = 64
        const val SLIDER_WIDTH = 55
        const val SLIDER_ROW_HEIGHT = 22
        const val SIZE_ROW_Y = 0
        const val SPEED_ROW_Y = 30
        const val DIRECTION_ROW_Y = 78
        const val DIRECTION_ROW_HEIGHT = 18
        const val DIRECTION_OPTION_HEIGHT = 16
        const val DIRECTION_X = 64
        const val DIRECTION_WIDTH = 120
        const val SETTINGS_HEIGHT = 100
        const val ROW_HEIGHT = 20
        const val SWATCH_SIZE = 16
        const val DELETE_SIZE = 11
        const val ADD_BUTTON_WIDTH = 30
        const val ADD_BUTTON_HEIGHT = 16
    }
}
