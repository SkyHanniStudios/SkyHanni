package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClickedThisFrame
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecorator
import at.hannibal2.skyhanni.utils.renderables.interactables.InteractionConfig
import net.minecraft.client.Minecraft
import java.awt.Color

/**
 * A text box above or below [root]. It takes input while it or [root] is hovered.
 */
class SearchBoxRenderable internal constructor(
    override val root: Renderable,
    private val searchPrefix: String,
    private val config: SearchBoxRenderableConfig,
) : RenderableDecorator {
    private val textInput = config.textInput
    private val textBoxHeight = (9 * config.scale).toInt() + 1
    private val textBoxSpace = config.ySpacing + textBoxHeight
    private val isTextBoxHidden get() = config.hideIfNoText && textInput.textBox.isEmpty()
    private val searchWidth: Int
        get() {
            val text = searchPrefix + textInput.editTextWithAlwaysCarriage()
            return (Minecraft.getInstance().font.width(text) * config.scale).toInt() + 1
        }

    override var width = root.width
        private set
    override var height = root.height + if (isTextBoxHidden) 0 else textBoxSpace
        private set
    override val horizontalAlign = root.horizontalAlign
    override val verticalAlign = root.verticalAlign

    init {
        textInput.registerToEvent(config.key) {
            val heightChanged = updateHeight()
            val widthChanged = updateWidth()
            if (heightChanged || widthChanged) config.onUpdateSize(this)
        }
    }

    private fun updateHeight(): Boolean {
        if (!config.hideIfNoText) return false
        val isHidden = height == root.height
        if (isTextBoxHidden == isHidden) return false
        height = root.height + if (isTextBoxHidden) 0 else textBoxSpace
        return true
    }

    private fun updateWidth(): Boolean {
        val newWidth = searchWidth
        width = when {
            newWidth > width -> newWidth
            width > root.width -> maxOf(root.width, newWidth)
            else -> return false
        }
        return true
    }

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        if (config.renderOnTop && !isTextBoxHidden) {
            renderText()
            DrawContextUtils.translate(0f, textBoxSpace.toFloat())
        }
        handleInput(mouseOffsetX, mouseOffsetY)
        if (isTextBoxHidden) {
            root.render(mouseOffsetX, mouseOffsetY)
        } else if (config.renderOnTop) {
            root.render(mouseOffsetX, mouseOffsetY + textBoxSpace)
            DrawContextUtils.translate(0f, -textBoxSpace.toFloat())
        } else {
            root.render(mouseOffsetX, mouseOffsetY)
            DrawContextUtils.translate(0f, config.ySpacing.toFloat())
            renderText()
            DrawContextUtils.translate(0f, -config.ySpacing.toFloat())
        }
    }

    private fun renderText() = RenderableUtils.renderString(searchPrefix + textInput.editText(), config.scale, config.color)

    private fun handleInput(mouseOffsetX: Int, mouseOffsetY: Int) {
        if (!config.isActive(this, mouseOffsetX, mouseOffsetY)) return textInput.disable()
        config.onHover(textInput)
        textInput.makeActive()
        textInput.handle()
        val textBoxY = mouseOffsetY + if (config.renderOnTop) 0 else root.height + config.ySpacing
        val isTextBoxHovered = isBoxHovered(mouseOffsetX, width, textBoxY, textBoxHeight)
        if (isTextBoxHovered && InputKeys.MOUSE_BUTTON_RIGHT.isKeyClickedThisFrame()) textInput.clear()
    }

    companion object {
        fun Renderable.Companion.searchBox(
            content: Renderable,
            searchPrefix: String,
            config: SearchBoxRenderableConfig.() -> Unit,
        ): Renderable = SearchBoxRenderable(content, searchPrefix, SearchBoxRenderableConfig().apply(config))
    }
}

/**
 * [onUpdateSize] runs when the search text makes the box bigger or smaller. A shared [textInput] needs its own [key] per listener.
 */
class SearchBoxRenderableConfig : InteractionConfig() {
    var textInput: TextInput = TextInput()
    var key: Int = 0
    var onUpdateSize: (Renderable) -> Unit = {}
    var onHover: (TextInput) -> Unit = {}
    var renderOnTop: Boolean = true
    var hideIfNoText: Boolean = true
    var ySpacing: Int = 0
    var scale: Double = 1.0
    var color: Color = Color.WHITE
}
