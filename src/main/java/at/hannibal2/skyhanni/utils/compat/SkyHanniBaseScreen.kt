package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.utils.InputKeys
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

@Suppress("UnusedParameter", "TooManyFunctions")
abstract class SkyHanniBaseScreen(title: Component = Component.empty()) : Screen(title), SkyHanniScreenHooks {

    val mc: Minecraft = Minecraft.getInstance()

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(context, mouseX, mouseY, delta)
        drawGuarded(context, mouseX, mouseY, delta)
    }

    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) =
        guarded("rendering background") {
            extractMenuBackground(context)
        }

    override fun mouseClicked(click: MouseButtonEvent, doubled: Boolean): Boolean {
        guarded("clicking mouse") {
            val mouseButton = InputConstants.Type.MOUSE.getOrCreate(click.button())
            onMouseClicked(click.x.toInt(), click.y.toInt(), mouseButton)
        }
        postHandleMouseInput()
        return super.mouseClicked(click, doubled)
    }

    open fun onMouseClicked(originalMouseX: Int, originalMouseY: Int, mouseButton: InputConstants.Key) {}

    override fun keyPressed(input: KeyEvent): Boolean {
        guarded("typing key") {
            onKeyTyped(null, InputKeys.keyEvent(input))
        }
        return super.keyPressed(input)
    }

    override fun charTyped(input: CharacterEvent): Boolean {
        guarded("typing key") {
            onKeyTyped(input.codepoint.toChar(), null)
        }
        return super.charTyped(input)
    }

    open fun onKeyTyped(typedChar: Char?, key: InputConstants.Key?) {}

    override fun mouseReleased(click: MouseButtonEvent): Boolean {
        guarded("releasing mouse") {
            onMouseReleased(click.x.toInt(), click.y.toInt(), click.button())
        }
        postHandleMouseInput()
        return super.mouseReleased(click)
    }

    open fun onMouseReleased(originalMouseX: Int, originalMouseY: Int, state: Int) {}

    override fun mouseDragged(click: MouseButtonEvent, mouseX: Double, mouseY: Double): Boolean {
        // TODO idk if mouseX is correct or if it should be click.x
        val mouseButton = InputConstants.Type.MOUSE.getOrCreate(click.button())
        guarded("clicking and moving mouse") {
            onMouseClickMove(mouseX.toInt(), mouseY.toInt(), mouseButton, 0L)
        }
        postHandleMouseInput()
        return super.mouseDragged(click, mouseX, mouseY)
    }

    open fun onMouseClickMove(originalMouseX: Int, originalMouseY: Int, mouseButton: InputConstants.Key, timeSinceLastClick: Long) {}

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        postHandleMouseInput()
        super.mouseMoved(mouseX, mouseY)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        postHandleMouseInput()
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    private fun postHandleMouseInput() = guarded("handling mouse input") { onHandleMouseInput() }

    open fun onHandleMouseInput() {}

    override fun onClose() {
        super.onClose()
        guarded("closing GUI") { guiClosed() }
    }

    open fun guiClosed() {}

    override fun init() {
        ToolTipData.lastSlot = null
        super.init()
        guarded("initializing GUI") { onInitGui() }
    }

    open fun onInitGui() {}

    fun drawDefaultBackground(mouseX: Int, mouseY: Int, partialTicks: Float) {
        extractMenuBackground(DrawContextUtils.drawContext)
    }

    open fun shouldShowItemList(): Boolean = false
}
