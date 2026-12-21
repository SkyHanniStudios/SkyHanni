package at.hannibal2.skyhanni.features.chat

import at.hannibal2.skyhanni.data.ChatManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ClipboardUtils
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.StringUtils.stripHypixelMessage
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.MouseCompat
import at.hannibal2.skyhanni.utils.compat.SkyHanniBaseScreen
import at.hannibal2.skyhanni.utils.compat.convertToJsonString
import at.hannibal2.skyhanni.utils.compat.formattedTextCompat
import at.hannibal2.skyhanni.utils.renderables.RenderableTooltips
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.ComponentRenderUtils
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence

class ChatHistoryGui(private val history: List<ChatManager.MessageFilteringResult>) : SkyHanniBaseScreen() {

    private var scroll = -1.0
    private val w = 500
    private var wasMouseButtonDown = false
    private val h = 300
    private val reasonMaxLength = history.maxOf { reasonLength(it) }

    private fun ChatManager.MessageFilteringResult.getReason(): String? =
        actionReason ?: modifiedReason

    private fun reasonLength(result: ChatManager.MessageFilteringResult): Int =
        result.getReason()?.let { fontRenderer().width(it) } ?: 0

    private val historySize =
        history.sumOf { splitLine(it.message).size * 10 + (it.modified?.let { mod -> splitLine(mod).size * 10 } ?: 0) }

    // TODO use Renderables instead
    override fun onDrawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {
        drawDefaultBackground(mouseX, mouseY, partialTicks)
        var queuedTooltip: List<String>? = null
        val l = (width / 2.0 - w / 2.0).toInt()
        val t = (height / 2.0 - h / 2.0).toInt()

        DrawContextUtils.translatedPushPopResult(x = l.toDouble(), y = t.toDouble()) {
            GuiRenderUtils.drawFloatingRectDark(0, 0, w, h)
            DrawContextUtils.translate(-l + 0.0, -t + 0.0)
            GuiRenderUtils.enableScissor(l + 5, t + 5, w + l - 5, h + t - 5)
            DrawContextUtils.translate(l + 0.0, t + 0.0)
            DrawContextUtils.translate(5.0, 5.0 - scroll)
            val offsetMouseX = mouseX - l
            val isMouseButtonDown = offsetMouseX in 0..w && mouseY in t..(t + h) && InputKeys.MOUSE_BUTTON_LEFT.isKeyHeld()
            var offsetMouseY = mouseY - (t - scroll).toInt() - 5

            for (msg in history) {
                val messageLines = splitLine(msg.message)
                val modifiedLines = msg.modified?.let { splitLine(it) }.orEmpty()
                val size = messageLines.size + modifiedLines.size

                val isHovered = offsetMouseX in 0..w && offsetMouseY in 0..<(size * 10) && mouseY >= t + 5

                if (isHovered) {
                    GuiRenderUtils.drawRect(0, -2, w, size * 10, 0x20FFFFFF)
                }

                GuiRenderUtils.drawString(msg.actionKind.renderedString, 0, 0, -1)
                msg.getReason()?.let {
                    GuiRenderUtils.drawString(it, ChatManager.ActionKind.maxLength + 5, 0, -1)
                }
                drawMultipleTextLines(messageLines, ChatManager.ActionKind.maxLength + reasonMaxLength + 10)
                msg.modified?.let {
                    GuiRenderUtils.drawString("§e§lNEW TEXT", 0, 0, -1)
                    drawMultipleTextLines(modifiedLines, ChatManager.ActionKind.maxLength + reasonMaxLength + 10)
                }

                if (isHovered && msg.hoverInfo.isNotEmpty()) queuedTooltip = msg.hoverInfo
                if (isHovered && KeyboardManager.isShiftKeyDown() && msg.hoverExtraInfo.isNotEmpty()) queuedTooltip = msg.hoverExtraInfo
                if (isHovered && (isMouseButtonDown && !wasMouseButtonDown)) {
                    if (KeyboardManager.isShiftKeyDown()) {
                        ClipboardUtils.copyToClipboardAsyncWithResponse(msg.message.convertToJsonString(), info = "Structured chat line")
                        ChatUtils.chat("Copied structured chat line to clipboard", false)
                    } else {
                        val message = msg.message.formattedTextCompat().stripHypixelMessage()
                        ClipboardUtils.copyToClipboardAsyncWithResponse(message, info = "Chat line")
                    }
                }
                offsetMouseY -= size * 10
            }
            GuiRenderUtils.disableScissor()
            wasMouseButtonDown = isMouseButtonDown
        }
        queuedTooltip?.let { tooltip ->
            RenderableTooltips.setTooltipForRender(tooltip.map(StringRenderable::from))
        }
    }

    private fun splitLine(comp: Component): List<FormattedCharSequence> {
        return ComponentRenderUtils.wrapComponents(
            comp, w - (ChatManager.ActionKind.maxLength + reasonMaxLength + 10 + 10), Minecraft.getInstance().font,
        )
    }

    override fun onInitGui() {
        if (this.scroll < 0) {
            setScroll(1000000000.0)
        }
    }

    private fun setScroll(newScroll: Double) {
        this.scroll = newScroll.coerceAtMost(historySize - h + 10.0).coerceAtLeast(0.0)
    }

    private fun drawMultipleTextLines(lines: List<FormattedCharSequence>, xPos: Int) {
        for (line in lines) {
            GuiRenderUtils.drawString(line, xPos, 0, -1)
            DrawContextUtils.translate(0f, 10f)
        }
    }

    private fun fontRenderer() = Minecraft.getInstance().font

    override fun onHandleMouseInput() {
        setScroll(scroll - MouseCompat.getScrollDelta())
    }
}
