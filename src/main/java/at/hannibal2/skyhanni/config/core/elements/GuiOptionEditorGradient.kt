package at.hannibal2.skyhanni.config.core.elements

import at.hannibal2.skyhanni.config.ConfigEditorGradient
import at.hannibal2.skyhanni.config.features.chroma.GradientSettings
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour
import io.github.notenoughupdates.moulconfig.common.IMinecraft
import io.github.notenoughupdates.moulconfig.common.text.StructuredText
import io.github.notenoughupdates.moulconfig.gui.GuiComponent
import io.github.notenoughupdates.moulconfig.gui.GuiImmediateContext
import io.github.notenoughupdates.moulconfig.gui.KeyboardEvent
import io.github.notenoughupdates.moulconfig.gui.MouseEvent
import io.github.notenoughupdates.moulconfig.gui.component.ColorSelectComponent
import io.github.notenoughupdates.moulconfig.gui.component.ColumnComponent
import io.github.notenoughupdates.moulconfig.gui.component.PanelComponent
import io.github.notenoughupdates.moulconfig.gui.component.SliderWithTextComponent
import io.github.notenoughupdates.moulconfig.gui.component.SpacerComponent
import io.github.notenoughupdates.moulconfig.gui.editors.GuiOptionEditorAccordion
import io.github.notenoughupdates.moulconfig.observer.GetSetter
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption
import me.owdding.chroma.gradient.util.GradientDirection

@Suppress("AvoidBritishSpelling")
class GuiOptionEditorGradient(option: ProcessedOption) : GuiOptionEditorAccordion(option, -1) {
    private val widthSlider = createSlider(
        minValue = WIDTH_MIN,
        maxValue = WIDTH_MAX,
        minStep = 1f,
        getValue = { it.width },
        update = { settings, value -> settings.copy(width = value) },
    )
    private val speedSlider = createSlider(
        minValue = SPEED_MIN,
        maxValue = SPEED_MAX,
        minStep = 0.1f,
        getValue = { it.speed },
        update = { settings, value -> settings.copy(speed = value) },
    )

    private val directionField = DirectionField()
    private val colorList = GuiOptionEditorChromaColourListComponent(
        currentColors = ::currentColors,
        updateColors = ::updateColors,
        openColorPicker = ::openColorPicker,
    )

    private val content = ColumnComponent(
        sliderField("Width", widthSlider),
        sliderField("Speed", speedSlider),
        directionField,
        SpacerComponent({ 0 }, { SECTION_GAP }),
        colorList,
    )
    private val accordionBody = object : GuiComponent() {
        override fun getWidth() = 0
        override fun getHeight() = if (toggled) content.height else 0

        override fun render(context: GuiImmediateContext) {
            if (toggled) content.render(context)
        }

        override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean =
            toggled && content.mouseEvent(mouseEvent, context)

        override fun keyboardEvent(event: KeyboardEvent, context: GuiImmediateContext): Boolean =
            toggled && content.keyboardEvent(event, context)
    }

    private val delegate = PanelComponent(ColumnComponent(super.getDelegate(), accordionBody))

    init {
        toggled = true
        require(option.get() is GradientSettings) {
            "${ConfigEditorGradient::class.simpleName} requires a GradientSettings field: ${option.debugDeclarationLocation}"
        }
    }

    override fun getDelegate(): GuiComponent = delegate

    override fun getHeight(): Int = delegate.height

    private fun sliderField(label: String, slider: SliderWithTextComponent) = object : GuiComponent() {
        override fun getWidth() = 0
        override fun getHeight() = SLIDER_ROW_HEIGHT

        private fun sliderX(context: GuiImmediateContext): Int =
            context.width - SLIDER_VISUAL_END - RIGHT_PADDING

        override fun render(context: GuiImmediateContext) {
            context.renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of(label),
                FIELD_PADDING,
                LABEL_Y,
                0xFFFFFFFF.toInt(),
                false,
            )
            val x = sliderX(context)
            context.renderContext.pushMatrix()
            context.renderContext.translate(x.toFloat(), SLIDER_Y.toFloat())
            slider.render(context.translated(x, SLIDER_Y, SLIDER_WIDTH, SLIDER_HEIGHT))
            context.renderContext.popMatrix()
        }

        override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
            val x = sliderX(context)
            return slider.mouseEvent(mouseEvent, context.translated(x, SLIDER_Y, SLIDER_WIDTH, SLIDER_HEIGHT))
        }

        override fun keyboardEvent(event: KeyboardEvent, context: GuiImmediateContext): Boolean {
            val x = sliderX(context)
            return slider.keyboardEvent(event, context.translated(x, SLIDER_Y, SLIDER_WIDTH, SLIDER_HEIGHT))
        }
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

    private inner class DirectionField : GuiComponent() {
        private val directions = GradientDirection.entries

        private val dropdown = object : GuiComponent() {
            override fun getWidth() = DROPDOWN_WIDTH
            override fun getHeight() = directions.size * DROPDOWN_ROW_HEIGHT

            override fun render(context: GuiImmediateContext) {
                context.renderContext.drawDarkRect(0, 0, width, height, false)
                directions.forEachIndexed { index, direction ->
                    if (direction == currentSettings().direction) {
                        context.renderContext.drawDarkRect(
                            1,
                            index * DROPDOWN_ROW_HEIGHT + 1,
                            width - 2,
                            DROPDOWN_ROW_HEIGHT - 2,
                            true,
                        )
                    }
                    context.renderContext.drawStringScaledMaxWidth(
                        StructuredText.of(direction.name),
                        IMinecraft.INSTANCE.defaultFontRenderer,
                        DROPDOWN_PADDING,
                        index * DROPDOWN_ROW_HEIGHT + DROPDOWN_TEXT_Y,
                        false,
                        width - DROPDOWN_PADDING * 2,
                        if (direction == currentSettings().direction) 0xFFFFFFFF.toInt() else 0xFFA0A0A0.toInt(),
                    )
                }
            }

            override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
                val click = mouseEvent as? MouseEvent.Click ?: return false
                if (!click.mouseState) return false
                if (click.mouseButton == InputConstants.MOUSE_BUTTON_LEFT && context.isHovered) {
                    val index = context.mouseY / DROPDOWN_ROW_HEIGHT
                    if (index in directions.indices) {
                        updateSettings { copy(direction = directions[index]) }
                    }
                }
                closeOverlay()
                return true
            }
        }

        override fun getWidth() = 0
        override fun getHeight() = DIRECTION_ROW_HEIGHT

        private fun controlX(context: GuiImmediateContext): Int =
            context.width - DROPDOWN_WIDTH - RIGHT_PADDING

        override fun render(context: GuiImmediateContext) {
            context.renderContext.drawString(
                IMinecraft.INSTANCE.defaultFontRenderer,
                StructuredText.of("Direction"),
                FIELD_PADDING,
                LABEL_Y,
                0xFFFFFFFF.toInt(),
                false,
            )
            val x = controlX(context)
            context.renderContext.drawDarkRect(x, CONTROL_Y, DROPDOWN_WIDTH, CONTROL_HEIGHT, false)
            context.renderContext.drawStringScaledMaxWidth(
                StructuredText.of(currentSettings().direction.name),
                IMinecraft.INSTANCE.defaultFontRenderer,
                x + DROPDOWN_PADDING,
                CONTROL_Y + DROPDOWN_TEXT_Y,
                false,
                DROPDOWN_WIDTH - DROPDOWN_PADDING * 2 - TRIANGLE_SPACE,
                0xFFFFFFFF.toInt(),
            )
            context.renderContext.drawOpenCloseTriangle(
                true,
                (x + DROPDOWN_WIDTH - TRIANGLE_SPACE).toFloat(),
                (CONTROL_Y + TRIANGLE_Y).toFloat(),
                TRIANGLE_SIZE,
                TRIANGLE_SIZE,
                -1,
            )
        }

        override fun mouseEvent(mouseEvent: MouseEvent, context: GuiImmediateContext): Boolean {
            val click = mouseEvent as? MouseEvent.Click ?: return false
            val x = controlX(context)
            if (!click.mouseState || click.mouseButton != InputConstants.MOUSE_BUTTON_LEFT ||
                context.mouseY !in CONTROL_Y until CONTROL_Y + CONTROL_HEIGHT ||
                context.mouseX !in x until x + DROPDOWN_WIDTH
            ) {
                return false
            }

            val overlayX = (context.renderOffsetX + x).coerceIn(
                0,
                IMinecraft.INSTANCE.scaledWidth - dropdown.width,
            )
            val anchorY = context.renderOffsetY + CONTROL_Y
            val overlayY = (if (anchorY + dropdown.height <= IMinecraft.INSTANCE.scaledHeight) {
                anchorY
            } else {
                anchorY + CONTROL_HEIGHT - dropdown.height
            }).coerceIn(0, IMinecraft.INSTANCE.scaledHeight - dropdown.height)
            openOverlay(dropdown, overlayX, overlayY)
            return true
        }
    }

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

    private fun currentSettings(): GradientSettings = option.get() as GradientSettings

    private fun currentColors(): List<ChromaColour> = currentSettings().colors

    private fun updateColors(update: MutableList<ChromaColour>.() -> Unit) {
        updateSettings { copy(colors = colors.toMutableList().apply(update)) }
    }

    private fun updateSettings(update: GradientSettings.() -> GradientSettings) {
        option.set(currentSettings().update())
    }

    private companion object {
        const val WIDTH_MIN = 1f
        const val WIDTH_MAX = 100f
        const val SPEED_MIN = 0f
        const val SPEED_MAX = 20f
        const val SLIDER_WIDTH = 55
        const val SLIDER_HEIGHT = 16
        const val SLIDER_ROW_HEIGHT = 26
        const val SLIDER_Y = 4
        const val SLIDER_VISUAL_END = 62
        const val RIGHT_PADDING = 4
        const val FIELD_PADDING = 4
        const val LABEL_Y = 9
        const val DIRECTION_ROW_HEIGHT = 24
        const val CONTROL_Y = 3
        const val CONTROL_HEIGHT = 18
        const val DROPDOWN_WIDTH = 120
        const val DROPDOWN_ROW_HEIGHT = 16
        const val DROPDOWN_PADDING = 4
        const val DROPDOWN_TEXT_Y = 3
        const val TRIANGLE_SPACE = 14
        const val TRIANGLE_Y = 5
        const val TRIANGLE_SIZE = 6f
        const val SECTION_GAP = 6
    }
}
