package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClickedThisFrame
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollInput
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.decorators.UnderlinedRenderable.Companion.underlined
import at.hannibal2.skyhanni.utils.renderables.interactables.HoverTipsRenderable.Companion.hoverTips
import at.hannibal2.skyhanni.utils.renderables.interactables.HoverableRenderable.Companion.hoverable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import java.awt.Color

class ClickableRenderable internal constructor(
    override val root: Renderable,
    private val config: ClickableRenderableConfig,
) : RenderableDecoratorOnlyRender {
    override val horizontalAlign = root.horizontalAlign
    override val verticalAlign = root.verticalAlign

    private val scrollInput = config.scrollValue?.let { ScrollInput.Companion.PureVertical(it) }

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        if (config.isActive(this, mouseOffsetX, mouseOffsetY)) handleClicks()
        root.render(mouseOffsetX, mouseOffsetY)
    }

    private fun handleClicks() {
        var processed = false
        for ([key, action] in config.clicks) {
            if (!key.isKeyClickedThisFrame()) continue
            action()
            processed = true
        }
        if (!processed) handleScroll()
    }

    private fun handleScroll() {
        val input = scrollInput ?: return
        input.update(true)
        when (input.asDirection()) {
            UP -> config.clicks[InputKeys.MOUSE_BUTTON_RIGHT]?.invoke()
            DOWN -> config.clicks[InputKeys.MOUSE_BUTTON_LEFT]?.invoke()
            NONE -> Unit
        }
        input.dispose()
    }

    companion object {
        fun Renderable.Companion.clickable(content: Renderable, config: ClickableRenderableConfig.() -> Unit): Renderable {
            val clickConfig = ClickableRenderableConfig().apply(config)
            return ClickableRenderable(clickConfig.withHover(content), clickConfig)
        }

        fun Renderable.Companion.clickable(text: String, config: ClickableRenderableConfig.() -> Unit): Renderable =
            clickable(text(text), config)
    }
}

/**
 * What every renderable that reacts to the mouse shares.
 */
abstract class InteractionConfig {
    var bypassChecks: Boolean = false
    var condition: () -> Boolean = { true }

    internal fun isActive(renderable: Renderable, mouseOffsetX: Int, mouseOffsetY: Int): Boolean =
        renderable.isHovered(mouseOffsetX, mouseOffsetY) && condition() && Renderable.shouldAllowLink(true, bypassChecks)
}

/**
 * With a [scrollValue], scrolling down counts as a left click and scrolling up as a right click. [tips] and [onHover] ignore the
 * [condition], the underline does not.
 */
class ClickableRenderableConfig : InteractionConfig() {
    var tips: List<Any>? = null
    var onHover: (() -> Unit)? = null
    var underlineColor: Color? = null
    var highlightsOnHoverSlots: List<Int> = emptyList()
    var scrollValue: ScrollValue? = null

    internal val clicks = mutableMapOf<InputConstants.Key, () -> Unit>()

    fun onClick(key: InputConstants.Key, action: () -> Unit) {
        clicks[key] = action
    }

    fun onLeftClick(action: () -> Unit) = onClick(InputKeys.MOUSE_BUTTON_LEFT, action)

    fun onRightClick(action: () -> Unit) = onClick(InputKeys.MOUSE_BUTTON_RIGHT, action)

    internal fun withHover(content: Renderable): Renderable {
        val underlined = withUnderline(content)
        tips?.let { return withTips(underlined, it) }
        val hoverAction = onHover ?: return underlined
        return Renderable.hoverable(underlined) {
            bypassChecks = this@ClickableRenderableConfig.bypassChecks
            highlightsOnHoverSlots = this@ClickableRenderableConfig.highlightsOnHoverSlots
            onHover = hoverAction
        }
    }

    private fun withUnderline(content: Renderable): Renderable {
        val color = underlineColor ?: return content
        return Renderable.hoverable(content) {
            hovered = content.underlined(color)
            bypassChecks = this@ClickableRenderableConfig.bypassChecks
            condition = this@ClickableRenderableConfig.condition
            highlightsOnHoverSlots = this@ClickableRenderableConfig.highlightsOnHoverSlots
        }
    }

    private fun withTips(content: Renderable, lines: List<Any>): Renderable = Renderable.hoverTips(content) {
        tips = lines
        bypassChecks = this@ClickableRenderableConfig.bypassChecks
        highlightsOnHoverSlots = this@ClickableRenderableConfig.highlightsOnHoverSlots
        this@ClickableRenderableConfig.onHover?.let { onHover = it }
    }
}
