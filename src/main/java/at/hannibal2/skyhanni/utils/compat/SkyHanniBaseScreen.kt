package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.InputKeys
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

@Suppress("UnusedParameter", "TooManyFunctions")
abstract class SkyHanniBaseScreen(title: Component = Component.empty()) : Screen(title) {
    //~ if < 26.4 'context: GuiGraphicsExtractor)' -> 'context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float)'
    override fun extractRenderState(context: GuiGraphicsExtractor) {
        //~ if < 26.4 '(context)' -> '(context, mouseX, mouseY, delta)'
        super.extractRenderState(context)
        //~ if < 26.4 'context.mouseX(), context.mouseY(), context.partialTicks()' -> 'mouseX, mouseY, delta'
        postDrawScreen(context, context.mouseX(), context.mouseY(), context.partialTicks())
    }
    //~ if < 26.4 'context: GuiGraphicsExtractor)' -> 'context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float)'
    override fun extractBackground(context: GuiGraphicsExtractor) {
        try {
            this.extractMenuBackground(context)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while rendering background", "screen" to this)
        }
    }

    private fun postDrawScreen(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTicks: Float) {
        DrawContextUtils.setContext(context)
        try {
            onDrawScreen(mouseX, mouseY, partialTicks)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while drawing screen", "screen" to this)
        }
        DrawContextUtils.clearContext()
    }

    open fun onDrawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {}

    override fun mouseClicked(click: MouseButtonEvent, doubled: Boolean): Boolean {
        postMouseClicked(click.x.toInt(), click.y.toInt(), click.button())
        postHandleMouseInput()
        return super.mouseClicked(click, doubled)
    }

    private fun postMouseClicked(originalMouseX: Int, originalMouseY: Int, mouseButton: Int) {
        try {
            val key = InputKeys.mouse(mouseButton)
            onMouseClicked(originalMouseX, originalMouseY, key)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while clicking mouse", "screen" to this)
        }
    }

    open fun onMouseClicked(originalMouseX: Int, originalMouseY: Int, key: InputConstants.Key) {}

    override fun keyPressed(input: KeyEvent): Boolean {
        val key = InputKeys.keyEvent(input)
        postKeyTyped(null, key)
        return super.keyPressed(input)
    }

    override fun charTyped(input: CharacterEvent): Boolean {
        postKeyTyped(input.codepoint.toChar(), null)
        return super.charTyped(input)
    }

    private fun postKeyTyped(typedChar: Char?, key: InputConstants.Key?) {
        try {
            onKeyTyped(typedChar, key)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while typing key", "screen" to this)
        }
    }

    open fun onKeyTyped(typedChar: Char?, key: InputConstants.Key?) {}

    override fun mouseReleased(click: MouseButtonEvent): Boolean {
        postMouseReleased(click.x.toInt(), click.y.toInt(), click.button())
        postHandleMouseInput()
        return super.mouseReleased(click)
    }

    private fun postMouseReleased(originalMouseX: Int, originalMouseY: Int, state: Int) {
        try {
            onMouseReleased(originalMouseX, originalMouseY, state)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while releasing mouse", "screen" to this)
        }
    }

    open fun onMouseReleased(originalMouseX: Int, originalMouseY: Int, state: Int) {}

    override fun mouseDragged(click: MouseButtonEvent, mouseX: Double, mouseY: Double): Boolean {
        // TODO idk if mouseX is correct or if it should be click.x
        postMouseClickMove(mouseX.toInt(), mouseY.toInt(), click.button(), 0L)
        postHandleMouseInput()
        return super.mouseDragged(click, mouseX, mouseY)
    }

    private fun postMouseClickMove(originalMouseX: Int, originalMouseY: Int, clickedMouseButton: Int, timeSinceLastClick: Long) {
        try {
            val key = InputKeys.mouse(clickedMouseButton)
            onMouseClickMove(originalMouseX, originalMouseY, key, timeSinceLastClick)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while clicking and moving mouse", "screen" to this)
        }
    }

    open fun onMouseClickMove(originalMouseX: Int, originalMouseY: Int, clickedMouseKey: InputConstants.Key, timeSinceLastClick: Long) {}

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        postHandleMouseInput()
        super.mouseMoved(mouseX, mouseY)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalAmount: Double, verticalAmount: Double): Boolean {
        postHandleMouseInput()
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)
    }

    private fun postHandleMouseInput() {
        try {
            onHandleMouseInput()
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while handling mouse input", "screen" to this)
        }
    }

    open fun onHandleMouseInput() {}

    override fun onClose() {
        super.onClose()
        postGuiClosed()
    }

    private fun postGuiClosed() {
        try {
            guiClosed()
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while closing GUI", "screen" to this)
        }
    }

    open fun guiClosed() {}

    override fun init() {
        super.init()
        postInitGui()
    }

    private fun postInitGui() {
        try {
            onInitGui()
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Error while initializing GUI", "screen" to this)
        }
    }

    open fun onInitGui() {}

    fun drawDefaultBackground(mouseX: Int, mouseY: Int, partialTicks: Float) {
        extractMenuBackground(DrawContextUtils.drawContext)
    }

    open fun shouldShowItemList(): Boolean = false
}
