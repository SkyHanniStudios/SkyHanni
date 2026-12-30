package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.data.HighlightOnHoverSlot
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableTooltips
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecorator
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import kotlin.math.max

class HoverableRenderable internal constructor(
    override val root: Renderable,
    private val config: HoverableRenderableConfig,
) : RenderableDecorator {
    private var showsHovered = false
    private val shown get() = if (showsHovered) config.hovered else root

    override val width = max(config.hovered.width, root.width)
    override val height = max(config.hovered.height, root.height)
    override val horizontalAlign get() = shown.horizontalAlign
    override val verticalAlign get() = shown.verticalAlign

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        val pair = Pair(mouseOffsetX, mouseOffsetY)
        showsHovered = config.isActive(this, mouseOffsetX, mouseOffsetY)
        if (showsHovered) {
            config.onHover()
            config.hovered.render(mouseOffsetX, mouseOffsetY)
            HighlightOnHoverSlot.currentSlots[pair] = config.highlightsOnHoverSlots
        } else {
            root.render(mouseOffsetX, mouseOffsetY)
            HighlightOnHoverSlot.currentSlots.remove(pair)
        }
    }

    companion object {
        fun Renderable.Companion.hoverable(content: Renderable, config: HoverableRenderableConfig.() -> Unit): Renderable =
            HoverableRenderable(content, HoverableRenderableConfig(content).apply(config))
    }
}

class HoverTipsRenderable internal constructor(
    override val root: Renderable,
    private val config: HoverTipsRenderableConfig,
) : RenderableDecoratorOnlyRender {
    private val tips = config.tips.mapNotNull { Renderable.fromAny(it) }

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        root.render(mouseOffsetX, mouseOffsetY)
        val pair = Pair(mouseOffsetX, mouseOffsetY)
        if (!isHovered(mouseOffsetX, mouseOffsetY)) {
            HighlightOnHoverSlot.currentSlots.remove(pair)
            return
        }
        if (!config.isActive(this, mouseOffsetX, mouseOffsetY)) return
        config.onHover()
        HighlightOnHoverSlot.currentSlots[pair] = config.highlightsOnHoverSlots
        DrawContextUtils.pushPop {
            RenderableTooltips.setTooltipForRender(
                tips = tips,
                stack = config.stack,
                borderColor = config.color,
                snapsToTopIfToLong = config.snapsToTopIfToLong,
                spacedTitle = config.spacedTitle,
            )
        }
    }

    companion object {
        fun Renderable.Companion.hoverTips(content: Any, config: HoverTipsRenderableConfig.() -> Unit): Renderable =
            HoverTipsRenderable(fromAny(content) ?: text("Error"), HoverTipsRenderableConfig().apply(config))
    }
}

class HoverableRenderableConfig(
    var hovered: Renderable,
    bypassChecks: Boolean = false,
    condition: () -> Boolean = { true },
    var highlightsOnHoverSlots: List<Int> = emptyList(),
    var onHover: () -> Unit = {},
) : InteractionConfig(bypassChecks, condition)

class HoverTipsRenderableConfig(
    var tips: List<Any> = emptyList(),
    var highlightsOnHoverSlots: List<Int> = emptyList(),
    var stack: SafeItemStack? = null,
    var color: LorenzColor? = null,
    var spacedTitle: Boolean = false,
    bypassChecks: Boolean = false,
    var snapsToTopIfToLong: Boolean = true,
    condition: () -> Boolean = { true },
    var onHover: () -> Unit = {},
) : InteractionConfig(bypassChecks, condition)
