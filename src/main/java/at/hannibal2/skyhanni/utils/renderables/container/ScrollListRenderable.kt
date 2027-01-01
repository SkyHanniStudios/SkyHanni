package at.hannibal2.skyhanni.utils.renderables.container

import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.render.ShaderRenderUtils
import at.hannibal2.skyhanni.utils.renderables.AlignmentConfig
import at.hannibal2.skyhanni.utils.renderables.DefaultAlignment
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXAligned
import at.hannibal2.skyhanni.utils.renderables.ScrollInput
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.interactables.InteractionConfig
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour

abstract class ScrollListRenderable internal constructor(
    final override val height: Int,
    private val config: ScrollListRenderableConfig,
) : Renderable {
    private val scrollUpTip = Renderable.text("§7§oMore items above (scroll)")
    private val scrollDownTip = Renderable.text("§7§oMore items below (scroll)")

    protected abstract val items: Collection<Renderable>
    protected abstract val virtualHeight: Int
    protected abstract val scroll: ScrollInput.Companion.Vertical

    override val horizontalAlign get() = config.horizontalAlign
    override val verticalAlign get() = config.verticalAlign

    private val overflows get() = virtualHeight > height
    private val maxScroll: Int
        get() {
            val upTipSpace = if (config.showScrollableTipsInList && !config.snapToItems) scrollUpTip.height else 0
            return virtualHeight - height + if (overflows) upTipSpace else 0
        }

    protected fun calculateWidth(reserveTips: Boolean = true): Int {
        val scrollbarWidth = if (config.showScrollbar && overflows) SCROLLBAR_WIDTH else 0
        val tipsWidth = if (reserveTips) maxOf(scrollDownTip.width, scrollUpTip.width) else 0
        return maxOf(items.maxOfOrNull { it.width } ?: 0, tipsWidth) + scrollbarWidth
    }

    protected fun createScroll() = ScrollInput.Companion.Vertical(config.scrollValue, 0, maxScroll, config.velocity, config.button)

    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
        scroll.update(config.isActive(this, mouseOffsetX, mouseOffsetY))

        val showsUpTip = config.showScrollableTipsInList && !scroll.atMinimum()
        val showsDownTip = config.showScrollableTipsInList && !scroll.atMaximum()
        val contentTop = if (showsUpTip) scrollUpTip.height else 0
        val downTipTop = height - if (showsDownTip) scrollDownTip.height else 0
        val contentBottom = downTipTop.coerceAtLeast(contentTop)

        if (showsUpTip) scrollUpTip.renderAtY(mouseOffsetX, mouseOffsetY, 0.0)
        if (config.snapToItems) {
            renderSnapped(mouseOffsetX, mouseOffsetY, contentTop, contentBottom, showsDownTip)
        } else {
            if (contentBottom > contentTop) renderItems(mouseOffsetX, mouseOffsetY, contentTop, contentBottom, scroll.asDouble())
            if (showsDownTip) scrollDownTip.renderAtY(mouseOffsetX, mouseOffsetY, downTipTop.toDouble())
        }
        if (config.showScrollbar && overflows) renderScrollbar()
    }

    private fun renderSnapped(mouseOffsetX: Int, mouseOffsetY: Int, contentTop: Int, contentBottom: Int, showsDownTip: Boolean) {
        val edges = items.runningFold(0) { edge, item -> edge + item.height }
        val tops = edges.dropLast(1)
        val start = tops.firstOrNull { it >= scroll.asInt() + contentTop } ?: tops.lastOrNull() ?: return
        val cutOffEnd = start + contentBottom - contentTop
        val end = edges.lastOrNull { it in start + 1..cutOffEnd } ?: cutOffEnd
        val itemsBottom = contentTop + end - start

        renderItems(mouseOffsetX, mouseOffsetY, contentTop, itemsBottom, start.toDouble())
        if (showsDownTip && end < edges.last()) scrollDownTip.renderAtY(mouseOffsetX, mouseOffsetY, itemsBottom.toDouble())
    }

    private fun renderItems(mouseOffsetX: Int, mouseOffsetY: Int, contentTop: Int, contentBottom: Int, scrollOffset: Double) {
        val mouseInContent = Renderable.currentRenderPassMousePosition?.let { [x, y] ->
            x - mouseOffsetX in 0 until width && y - mouseOffsetY in contentTop until contentBottom
        } ?: false
        GuiRenderUtils.enableScissor(0, contentTop, width, contentBottom)
        try {
            Renderable.withHoverSuppressed(!mouseInContent) {
                renderVisibleItems(mouseOffsetX, mouseOffsetY, contentTop, contentBottom - contentTop, scrollOffset)
            }
        } finally {
            GuiRenderUtils.disableScissor()
        }
    }

    private fun renderVisibleItems(mouseOffsetX: Int, mouseOffsetY: Int, contentTop: Int, contentHeight: Int, scrollOffset: Double) {
        val visibleEnd = scrollOffset + contentHeight
        var virtualY = 0
        for (item in items) {
            if (virtualY > visibleEnd) return
            val itemEnd = virtualY + item.height
            if (itemEnd >= scrollOffset) item.renderAtY(mouseOffsetX, mouseOffsetY, contentTop + virtualY - scrollOffset)
            virtualY = itemEnd
        }
    }

    private fun renderScrollbar() {
        val barX = width - 4
        val thumbHeight = (height.toFloat() / virtualHeight * height).toInt().coerceAtLeast(8)
        val progress = scroll.asDouble() / maxScroll.coerceAtLeast(1).toFloat()
        val thumbY = (progress * (height - thumbHeight)).toInt()
        ShaderRenderUtils.drawRoundRectDeferred(barX, 0, 4, height, config.scrollbarTrackColor.toColor().rgb, 2, 1f)
        ShaderRenderUtils.drawRoundRectDeferred(barX, thumbY, 4, thumbHeight, config.scrollbarThumbColor.toColor().rgb, 2, 1f)
    }

    private fun Renderable.renderAtY(mouseOffsetX: Int, mouseOffsetY: Int, y: Double) {
        RenderableUtils.withOffset(mouseOffsetX, mouseOffsetY, y = y) { offsetX, offsetY ->
            renderXAligned(offsetX, offsetY, this@ScrollListRenderable.width)
        }
    }

    companion object {
        private const val SCROLLBAR_WIDTH = 7

        fun Renderable.Companion.scrollList(
            items: List<Renderable>,
            height: Int,
            config: ScrollListRenderableConfig.() -> Unit,
        ): Renderable = FixedScrollList(items, height, ScrollListRenderableConfig().apply(config))

        /**
         * Entries of [content] without a search text are never filtered out.
         */
        fun Renderable.Companion.searchableScrollList(
            content: Map<Renderable, String?>,
            height: Int,
            textInput: TextInput,
            key: Int,
            config: ScrollListRenderableConfig.() -> Unit,
        ): Renderable = SearchableScrollList(content, height, textInput, key, ScrollListRenderableConfig().apply(config))
    }
}

internal class FixedScrollList(
    override val items: List<Renderable>,
    height: Int,
    config: ScrollListRenderableConfig,
) : ScrollListRenderable(height, config) {
    override val virtualHeight = items.sumOf { it.height }
    override val width = calculateWidth()
    override val scroll = createScroll()
}

internal class SearchableScrollList(
    content: Map<Renderable, String?>,
    height: Int,
    textInput: TextInput,
    key: Int,
    config: ScrollListRenderableConfig,
) : ScrollListRenderable(height, config) {
    override var items: Set<Renderable> = Renderable.filterList(content, textInput.textBox)
    override val virtualHeight get() = items.sumOf { it.height }
    override val width get() = calculateWidth()
    override var scroll = createScroll()

    init {
        textInput.registerToEvent(key) {
            items = Renderable.filterList(content, textInput.textBox)
            scroll = createScroll()
        }
    }
}

open class ScrollListRenderableConfig(
    var scrollValue: ScrollValue = ScrollValue(),
    var velocity: Double = 2.0,
    var button: InputConstants.Key? = null,
    bypassChecks: Boolean = false,
    condition: () -> Boolean = { true },
    alignment: AlignmentConfig = DefaultAlignment(),
    var showScrollableTipsInList: Boolean = false,
    var showScrollbar: Boolean = false,
    var scrollbarTrackColor: ChromaColour = defaultTrackColor,
    var scrollbarThumbColor: ChromaColour = defaultThumbColor,
    var snapToItems: Boolean = false,
) : InteractionConfig(bypassChecks, condition), AlignmentConfig by alignment {
    companion object {
        internal val defaultTrackColor = ChromaColour.fromStaticRGB(40, 40, 60, 200)
        internal val defaultThumbColor = ChromaColour.fromStaticRGB(100, 100, 200, 200)
    }
}
