package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClickedThisFrame
import at.hannibal2.skyhanni.utils.renderables.AlignmentConfig
import at.hannibal2.skyhanni.utils.renderables.DefaultAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecorator
import com.mojang.blaze3d.platform.InputConstants

/**
 * A button that stays pressed until the next click.
 */
class DarkRectButtonRenderable internal constructor(
    override val root: Renderable,
    private val config: DarkRectButtonRenderableConfig,
) : RenderableDecorator {
    private var state = config.startState

    override val width = root.width + config.padding * 2
    override val height = root.height + config.padding * 2
    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        val active = isHovered(mouseOffsetX, mouseOffsetY) && config.condition(state) &&
            RenderableInteraction.shouldAllowLink(config.bypassChecks)
        if (active) handleHover()
        if (state) GuiRenderUtils.drawFloatingRectLight(0, 0, width, height, shadow = active)
        else GuiRenderUtils.drawFloatingRectDark(0, 0, width, height, shadow = active)

        val padding = config.padding
        RenderableUtils.withOffset(mouseOffsetX, mouseOffsetY, padding, padding, root::render)
    }

    private fun handleHover() {
        if (config.button.isKeyClickedThisFrame()) {
            state = !state
            config.onClick(state)
        }
        config.onHover(state)
    }

    companion object {
        fun Renderable.Companion.darkRectButton(content: Renderable, config: DarkRectButtonRenderableConfig.() -> Unit): Renderable =
            DarkRectButtonRenderable(content, DarkRectButtonRenderableConfig().apply(config))
    }
}

class DarkRectButtonRenderableConfig(
    var onClick: (state: Boolean) -> Unit = {},
    var onHover: (state: Boolean) -> Unit = {},
    var button: InputConstants.Key = InputKeys.MOUSE_BUTTON_LEFT,
    var bypassChecks: Boolean = false,
    var condition: (state: Boolean) -> Boolean = { true },
    var startState: Boolean = false,
    var padding: Int = 2,
    alignment: AlignmentConfig = DefaultAlignment(),
) : AlignmentConfig by alignment
