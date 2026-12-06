package at.hannibal2.skyhanni.features.misc.massconfiguration

import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.chat.TextHelper.splitLines
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.MouseCompat
import at.hannibal2.skyhanni.utils.compat.SkyHanniBaseScreen
import at.hannibal2.skyhanni.utils.renderables.RenderableTooltips
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import net.minecraft.client.Minecraft
import kotlin.math.max
import kotlin.math.min

class DefaultConfigOptionGui(
    private val orderedOptions: Map<Category, List<FeatureToggleableOption>>,
    old: String,
    new: String,
) : SkyHanniBaseScreen() {

    private val guiTitle = if (old == "null") {
        if (new == "null")
            "§5SkyHanni Default Options"
        else
            "§5SkyHanni Options In Version $new"
    } else {
        if (new == "null")
            "§5SkyHanni Options since $old"
        else
            "§5SkyHanni Options $old → $new"
    }

    private val xSize = 400
    private val ySize = 300
    private val barSize = 40
    private val padding = 10
    private var wasMouseDown = false
    private val cardHeight = 30

    private var currentScrollOffset = 0

    private val resetSuggestionState =
        orderedOptions.keys.associateWith { ResetSuggestionState.LEAVE_DEFAULTS }.toMutableMap()

    @Suppress("CyclomaticComplexMethod", "LongMethod")
    override fun onDrawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {
        drawDefaultBackground(mouseX, mouseY, partialTicks)
        GuiRenderUtils.drawFloatingRectDark((width - xSize) / 2, (height - ySize) / 2, xSize, ySize)
        var hoveringTextToDraw: List<String>? = null
        val x = mouseX - ((width - xSize) / 2) - padding
        val isMouseDown = InputKeys.MOUSE_BUTTON_LEFT.isKeyHeld()
        val shouldClick = isMouseDown && !wasMouseDown
        wasMouseDown = isMouseDown
        val isMouseInScrollArea =
            x in 0..xSize && mouseY in ((height - ySize) / 2) + barSize..((height + ySize) / 2 - barSize)
        var y = mouseY - ((height - ySize) / 2 + barSize) + currentScrollOffset
        val font = Minecraft.getInstance().font

        DrawContextUtils.pushPop {
            DrawContextUtils.translate(width / 2F, (height - ySize) / 2F)
            DrawContextUtils.scale(2f, 2f)
            // Todo, this is the only usage of this function.
            //  If this is reusable, make it a renderable, if not, re-implement.
            GuiRenderUtils.drawStringCenteredScaledMaxWidth(
                guiTitle,
                0F,
                font.lineHeight.toFloat(),
                false,
                xSize / 2 - padding,
                -1,
            )
        }

        DrawContextUtils.translatedPushPopResult(
            x = (width - xSize) / 2F + padding,
            y = (height + ySize) / 2F - font.lineHeight * 2,
        ) {
            var i = 0
            fun button(title: String, tooltip: List<String>, func: () -> Unit) {
                val width = font.width(title)
                var overMouse = false
                if (mouseX - ((this.width - xSize) / 2 + padding) in i..(i + width) &&
                    mouseY - (height + ySize) / 2 in -barSize..0
                ) {
                    overMouse = true
                    hoveringTextToDraw = tooltip
                    if (shouldClick) {
                        func()
                    }
                }
                GuiRenderUtils.drawFloatingRectDark(i - 1, -3, width + 4, 14)
                GuiRenderUtils.drawString(
                    title,
                    2 + i.toFloat(),
                    0F,
                    if (overMouse) 0xFF00FF00.toInt() else -1,
                    overMouse,
                )
                i += width + 12
            }
            button("Apply choices", emptyList()) {
                DefaultConfigFeatures.applyCategorySelections(resetSuggestionState, orderedOptions)
                MinecraftCompat.screen = null
            }
            button("Turn all on", emptyList()) {
                for (entry in resetSuggestionState.entries) {
                    entry.setValue(ResetSuggestionState.TURN_ALL_ON)
                    orderedOptions[entry.key]?.let { opts ->
                        opts.forEach { it.toggleOverride = null }
                    }
                }
            }
            button("Turn all off", emptyList()) {
                for (entry in resetSuggestionState.entries) {
                    entry.setValue(ResetSuggestionState.TURN_ALL_OFF)
                    orderedOptions[entry.key]?.let { opts ->
                        opts.forEach { it.toggleOverride = null }
                    }
                }
            }
            button("Leave all untouched", emptyList()) {
                for (entry in resetSuggestionState.entries) {
                    entry.setValue(ResetSuggestionState.LEAVE_DEFAULTS)
                    orderedOptions[entry.key]?.let { opts ->
                        opts.forEach { it.toggleOverride = null }
                    }
                }
            }
            button("Cancel", emptyList()) {
                MinecraftCompat.screen = null
            }
        }

        DrawContextUtils.pushPop {
            GuiRenderUtils.enableScissor(
                (width - xSize) / 2,
                (height - ySize) / 2 + barSize,
                (width + xSize) / 2,
                (height + ySize) / 2 - barSize,
            )
            DrawContextUtils.translate(
                (width - xSize) / 2F + padding,
                (height - ySize) / 2F + barSize - currentScrollOffset,
            )

            for ((cat) in orderedOptions.entries) {
                val suggestionState = resetSuggestionState[cat] ?: continue

                GuiRenderUtils.drawRect(0, 0, xSize - padding * 2, 1, 0xFF808080.toInt())
                GuiRenderUtils.drawRect(0, 30, xSize - padding * 2, cardHeight + 1, 0xFF808080.toInt())
                GuiRenderUtils.drawRect(0, 0, 1, cardHeight, 0xFF808080.toInt())
                GuiRenderUtils.drawRect(xSize - padding * 2 - 1, 0, xSize - padding * 2, cardHeight, 0xFF808080.toInt())

                GuiRenderUtils.drawString("§e${cat.name} ${suggestionState.label}", 4, 4)
                GuiRenderUtils.drawStrings("§r${cat.description}".splitLines(xSize - padding * 2 - 8), 4, 14, -1)

                if (isMouseInScrollArea && y in 0..cardHeight) {
                    hoveringTextToDraw = listOf(
                        "§e${cat.name}",
                        "§r${cat.description}",
                        "§rCurrent plan: ${suggestionState.label}",
                        "§aClick to toggle!",
                        "§rHold shift to show all options",
                    )

                    if (KeyboardManager.isShiftKeyDown()) {
                        hoveringTextToDraw = listOf(
                            "§e${cat.name}",
                            "§r${cat.description}",
                        ) + orderedOptions[cat]?.let { opts ->
                            opts.map { "§r - §a" + it.name }
                        }.orEmpty()
                    }

                    if (shouldClick) {
                        resetSuggestionState[cat] = suggestionState.next
                        orderedOptions[cat]?.let { opts ->
                            opts.forEach { it.toggleOverride = null }
                        }
                    }
                }

                y -= cardHeight
                DrawContextUtils.translate(0F, cardHeight.toFloat())
            }

        }
        GuiRenderUtils.disableScissor()

        hoveringTextToDraw?.let { tooltip ->
            RenderableTooltips.setTooltipForRender(tooltip.map(StringRenderable::from))
        }
    }

    private fun scroll(s: Int) {
        currentScrollOffset =
            max(0, min(s, (orderedOptions.size + 1) * cardHeight - ySize + barSize + padding * 2))
    }

    override fun onHandleMouseInput() {
        if (MouseCompat.getScrollDelta() != 0)
            scroll(currentScrollOffset - MouseCompat.getScrollDelta())
    }
}
