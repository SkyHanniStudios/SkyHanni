package at.hannibal2.skyhanni.utils.renderables


import at.hannibal2.skyhanni.config.core.config.gui.GuiPositionEditor
import at.hannibal2.skyhanni.config.features.skillprogress.SkillProgressBarConfig
import at.hannibal2.skyhanni.data.GuiData
import at.hannibal2.skyhanni.data.RenderData
import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.filterNotNullValues
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.container.DoubleLayeredRenderable.Companion.doubleLayered
import at.hannibal2.skyhanni.utils.renderables.container.FixedSizeRenderable.Companion.fixedSizeColumn
import at.hannibal2.skyhanni.utils.renderables.container.FixedSizeRenderable.Companion.fixedSizeLine
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderable.Companion.scrollList
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderable.Companion.searchableScrollList
import at.hannibal2.skyhanni.utils.renderables.container.ScrollListRenderableConfig
import at.hannibal2.skyhanni.utils.renderables.container.SearchBoxRenderable.Companion.searchBox
import at.hannibal2.skyhanni.utils.renderables.container.table.SearchableScrollTable.Companion.searchableScrollTable
import at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background
import at.hannibal2.skyhanni.utils.renderables.decorators.BoundsRenderable
import at.hannibal2.skyhanni.utils.renderables.decorators.UnderlinedRenderable.Companion.underlined
import at.hannibal2.skyhanni.utils.renderables.interactables.ClickableRenderable.Companion.clickable
import at.hannibal2.skyhanni.utils.renderables.interactables.DarkRectButtonRenderable.Companion.darkRectButton
import at.hannibal2.skyhanni.utils.renderables.interactables.HoverTipsRenderable.Companion.hoverTips
import at.hannibal2.skyhanni.utils.renderables.interactables.HoverableRenderable.Companion.hoverable
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.ProgressBarRenderable.Companion.progressBar
import at.hannibal2.skyhanni.utils.renderables.primitives.placeholder
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.inventory.SignEditScreen
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import java.awt.Color

@Suppress("TooManyFunctions")
interface Renderable {

    val width: Int
    val height: Int

    val horizontalAlign: HorizontalAlignment
    val verticalAlign: VerticalAlignment

    fun isHovered(mouseOffsetX: Int, mouseOffsetY: Int) = isBoxHovered(mouseOffsetX, width, mouseOffsetY, height)

    fun isBoxHovered(mouseOffsetX: Int, width: Int, mouseOffsetY: Int, height: Int) =
        !hoverSuppressed && currentRenderPassMousePosition?.let { [x, y] ->
            x >= mouseOffsetX && x < mouseOffsetX + width && y >= mouseOffsetY && y < mouseOffsetY + height
        } ?: false

    /**
     * Render the renderable. Enough said?
     * Pos X and pos Y are relative to the mouse position.
     * (the GL matrix stack should already be pre transformed)
     *
     * @param mouseOffsetX The X offset of the mouse at this pass of rendering.
     * @param mouseOffsetY The Y offset of the mouse at this pass of rendering.
     */
    fun render(mouseOffsetX: Int, mouseOffsetY: Int)

    companion object {

        val logger = SkyHanniLogger("debug/renderable")
        var currentRenderPassMousePosition: Pair<Int, Int>? = null
        private var hoverSuppressed = false

        fun <T> withMousePosition(mousePositionX: Int, mousePositionY: Int, block: () -> T): T {
            val last = currentRenderPassMousePosition
            try {
                currentRenderPassMousePosition = Pair(mousePositionX, mousePositionY)
                return block()
            } finally {
                currentRenderPassMousePosition = last
            }
        }

        internal fun withHoverSuppressed(suppressed: Boolean, block: () -> Unit) {
            val last = hoverSuppressed
            hoverSuppressed = last || suppressed
            try {
                block()
            } finally {
                hoverSuppressed = last
            }
        }

        fun fromAny(any: Any?, itemScale: Double = NeuItems.ITEM_FONT_SIZE): Renderable? = when (any) {
            null -> placeholder(12)
            is Renderable -> any
            is String -> text(any)
            is Component -> text(any)
            is SafeItemStack -> item(any) { scale = itemScale }
            else -> null
        }

        @Deprecated("Use Renderable.clickable with a config block and underlineColor instead")
        fun link(text: String, bypassChecks: Boolean = false, onLeftClick: () -> Unit): Renderable =
            link(text(text), onLeftClick, bypassChecks = bypassChecks)

        @Deprecated("Use Renderable.clickable with a config block and underlineColor instead")
        fun optionalLink(
            text: String,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            highlightsOnHoverSlots: List<Int> = emptyList(),
            condition: () -> Boolean = { true },
        ): Renderable = link(
            text(text),
            onLeftClick,
            bypassChecks,
            highlightsOnHoverSlots = highlightsOnHoverSlots,
            condition,
        )

        @Deprecated("Use Renderable.clickable with a config block and underlineColor instead")
        fun link(
            renderable: Renderable,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            highlightsOnHoverSlots: List<Int> = emptyList(),
            condition: () -> Boolean = { true },
            underlineColor: Color = Color.WHITE,
        ): Renderable = Renderable.clickable(renderable) {
            this.onLeftClick(onLeftClick)
            this.bypassChecks = bypassChecks
            this.highlightsOnHoverSlots = highlightsOnHoverSlots
            this.condition = condition
            this.underlineColor = underlineColor
        }

        @Deprecated("Use Renderable.clickable with a config block instead")
        fun clickable(
            text: String,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ): Renderable = clickable(text(text), onLeftClick, bypassChecks, condition, tips, onHover)

        @Deprecated("Use Renderable.clickable with a config block instead")
        fun clickable(
            render: Renderable,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ): Renderable = clickable(render, mapOf(InputKeys.MOUSE_BUTTON_LEFT to onLeftClick), bypassChecks, condition, tips, onHover)

        @Deprecated("Use Renderable.clickable with a config block instead")
        fun clickable(
            text: String,
            /**
             * This should be a direct map of key constant to the unit that should be invoked.
             * Use [at.hannibal2.skyhanni.utils.InputKeys].
             */
            onAnyClick: Map<InputConstants.Key, () -> Unit>,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ): Renderable = clickable(text(text), onAnyClick, bypassChecks, condition, tips, onHover)

        @Deprecated("Use Renderable.clickable with a config block instead")
        fun clickable(
            render: Renderable,
            /**
             * This should be a direct map of key constant to the unit that should be invoked.
             * Use [at.hannibal2.skyhanni.utils.InputKeys].
             */
            onAnyClick: Map<InputConstants.Key, () -> Unit>,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ): Renderable = Renderable.clickable(render) {
            for ([key, action] in onAnyClick) onClick(key, action)
            this.bypassChecks = bypassChecks
            this.condition = condition
            this.tips = tips
            this.onHover = onHover
        }

        @Deprecated("Use Renderable.clickable with a config block and scrollValue instead")
        fun clickableAndScrollable(
            render: Renderable,
            onAnyClick: Map<InputConstants.Key, () -> Unit>,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            scrollValue: ScrollValue = ScrollValue(),
        ): Renderable = Renderable.clickable(render) {
            for ([key, action] in onAnyClick) onClick(key, action)
            this.bypassChecks = bypassChecks
            this.condition = condition
            this.scrollValue = scrollValue
        }

        @Deprecated("Use Renderable.hoverTips with a config block instead")
        fun hoverTips(
            content: Any,
            tips: List<Any>,
            highlightsOnHoverSlots: List<Int> = emptyList(),
            stack: SafeItemStack? = null,
            color: LorenzColor? = null,
            spacedTitle: Boolean = false,
            bypassChecks: Boolean = false,
            snapsToTopIfToLong: Boolean = true,
            condition: () -> Boolean = { true },
            onHover: () -> Unit = {},
        ): Renderable = Renderable.hoverTips(content) {
            this.tips = tips
            this.highlightsOnHoverSlots = highlightsOnHoverSlots
            this.stack = stack
            this.color = color
            this.spacedTitle = spacedTitle
            this.bypassChecks = bypassChecks
            this.snapsToTopIfToLong = snapsToTopIfToLong
            this.condition = condition
            this.onHover = onHover
        }

        internal fun shouldAllowLink(debug: Boolean = false, bypassChecks: Boolean): Boolean {
            val guiScreen = MinecraftCompat.screen ?: return false

            // Never support grayed out inventories
            if (RenderData.outsideInventory) return false

            if (bypassChecks) return true

            val inMenu = MinecraftCompat.screen !is PauseScreen
            val isGuiPositionEditor = guiScreen !is GuiPositionEditor
            val isNotInSignAndOnSlot = if (guiScreen !is SignEditScreen) {
                ToolTipData.lastSlot == null
                    || GuiData.preDrawEventCancelled
            } else true
            val isConfigScreen = !ConfigUtils.configScreenCurrentlyOpen

            val openGui = guiScreen.javaClass.name ?: "none"
            val isInSkytilsPv = openGui == "gg.skytils.skytilsmod.gui.profile.ProfileGui"
            val isInSkytilsSettings =
                openGui.let { it.startsWith("gg.skytils.vigilance.gui.") || it.startsWith("gg.skytils.skytilsmod.gui.") }

            val result =
                isGuiPositionEditor &&
                    inMenu &&
                    isNotInSignAndOnSlot &&
                    isConfigScreen &&
                    !isInSkytilsPv &&
                    !isInSkytilsSettings

            if (debug) {
                if (!result) {
                    logger.log("")
                    logger.log("blocked link because:")
                    if (!isGuiPositionEditor) logger.log("isGuiPositionEditor")
                    if (!inMenu) logger.log("inMenu")
                    if (!isNotInSignAndOnSlot) logger.log("isNotInSignAndOnSlot")
                    if (!isConfigScreen) logger.log("isConfigScreen")
                    if (isInSkytilsPv) logger.log("isInSkytilsPv")
                    if (isInSkytilsSettings) logger.log("isInSkytilsSettings")
                    logger.log("")
                } else {
                    logger.log("allowed click")
                }
            }

            return result
        }

        @Deprecated("Use the underlined extension on the renderable instead")
        fun underlined(renderable: Renderable, color: Color = Color.WHITE): Renderable = renderable.underlined(color)

        @Deprecated("Use Renderable.hoverable with a config block instead")
        fun hoverable(
            hovered: Renderable,
            unHovered: Renderable,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            highlightsOnHoverSlots: List<Int> = emptyList(),
            onHover: () -> Unit = {},
        ): Renderable = Renderable.hoverable(unHovered) {
            this.hovered = hovered
            this.bypassChecks = bypassChecks
            this.condition = condition
            this.highlightsOnHoverSlots = highlightsOnHoverSlots
            this.onHover = onHover
        }

        @Deprecated("Use Renderable.doubleLayered with a config block instead")
        fun doubleLayered(
            bottomLayer: Renderable,
            topLayer: Renderable,
            blockBottomHover: Boolean = true,
            forceBottomRenderFirst: Boolean = false,
        ): Renderable = Renderable.doubleLayered(bottomLayer, topLayer) {
            this.blockBottomHover = blockBottomHover
            this.forceBottomRenderFirst = forceBottomRenderFirst
        }

        @Deprecated("Use Renderable.searchBox with a config block instead")
        fun searchBox(
            content: Renderable,
            searchPrefix: String,
            onUpdateSize: (Renderable) -> Unit,
            textInput: TextInput = TextInput(),
            shouldRenderTopElseBottom: Boolean = true,
            hideIfNoText: Boolean = true,
            ySpacing: Int = 0,
            onHover: (TextInput) -> Unit = {},
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            scale: Double = 1.0,
            color: Color = Color.WHITE,
            key: Int = 0,
        ): Renderable = Renderable.searchBox(content, searchPrefix) {
            this.onUpdateSize = onUpdateSize
            this.textInput = textInput
            this.renderOnTop = shouldRenderTopElseBottom
            this.hideIfNoText = hideIfNoText
            this.ySpacing = ySpacing
            this.onHover = onHover
            this.bypassChecks = bypassChecks
            this.condition = condition
            this.scale = scale
            this.color = color
            this.key = key
        }

        @Deprecated("Use Renderable.progressBar with a config block instead")
        fun progressBar(
            percent: Double,
            startColor: Color = Color(255, 0, 0),
            endColor: Color = Color(0, 255, 0),
            useChroma: Boolean = false,
            texture: SkillProgressBarConfig.TexturedBar.UsedTexture? = null,
            width: Int = 182,
            height: Int = 5,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = Renderable.progressBar(percent) {
            this.startColor = startColor
            this.endColor = endColor
            this.useChroma = useChroma
            this.texture = texture
            this.width = width
            this.height = height
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }

        @Deprecated("Use renderBounds from BoundsRenderable instead")
        fun Renderable.renderBounds(color: Color = LorenzColor.GREEN.toColor().addAlpha(100)): Renderable = BoundsRenderable(this, color)

        @Deprecated("Use Renderable.darkRectButton with a config block instead")
        fun darkRectButton(
            content: Renderable,
            onClick: (Boolean) -> Unit,
            onHover: (Boolean) -> Unit = {},
            button: InputConstants.Key = InputKeys.MOUSE_BUTTON_LEFT,
            bypassChecks: Boolean = false,
            condition: (Boolean) -> Boolean = { true },
            startState: Boolean = false,
            padding: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = Renderable.darkRectButton(content) {
            this.onClick = onClick
            this.onHover = onHover
            this.button = button
            this.bypassChecks = bypassChecks
            this.condition = condition
            this.startState = startState
            this.padding = padding
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }

        @Deprecated("Use Renderable.fixedSizeLine with a config block instead")
        fun fixedSizeLine(
            content: Renderable,
            width: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = Renderable.fixedSizeLine(content, width) {
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }

        @Deprecated("Use Renderable.fixedSizeLine with a config block instead")
        fun fixedSizeLine(
            content: List<Renderable>,
            width: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = Renderable.fixedSizeLine(content, width) {
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }

        @Deprecated("Use Renderable.fixedSizeColumn with a config block instead")
        fun fixedSizeColumn(
            content: Renderable,
            height: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = Renderable.fixedSizeColumn(content, height) {
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
        }

        @Deprecated("Use Renderable.scrollList with a config block instead")
        fun scrollList(
            list: List<Renderable>,
            height: Int,
            scrollValue: ScrollValue = ScrollValue(),
            velocity: Double = 2.0,
            button: InputConstants.Key? = null,
            bypassChecks: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
            showScrollableTipsInList: Boolean = false,
            showScrollbar: Boolean = false,
            scrollbarTrackColor: ChromaColour = ScrollListRenderableConfig.defaultTrackColor,
            scrollbarThumbColor: ChromaColour = ScrollListRenderableConfig.defaultThumbColor,
        ): Renderable = Renderable.scrollList(list, height) {
            this.scrollValue = scrollValue
            this.velocity = velocity
            this.button = button
            this.bypassChecks = bypassChecks
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            this.showScrollableTipsInList = showScrollableTipsInList
            this.showScrollbar = showScrollbar
            this.scrollbarTrackColor = scrollbarTrackColor
            this.scrollbarThumbColor = scrollbarThumbColor
        }

        @Deprecated("Use Renderable.searchableScrollList with a config block instead")
        fun searchableScrollList(
            content: Map<Renderable, String?>,
            height: Int,
            scrollValue: ScrollValue = ScrollValue(),
            velocity: Double = 2.0,
            button: InputConstants.Key? = null,
            textInput: TextInput,
            key: Int,
            bypassChecks: Boolean = false,
            showScrollableTipsInList: Boolean = false,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
            showScrollbar: Boolean = false,
            scrollbarTrackColor: ChromaColour = ScrollListRenderableConfig.defaultTrackColor,
            scrollbarThumbColor: ChromaColour = ScrollListRenderableConfig.defaultThumbColor,
        ): Renderable = Renderable.searchableScrollList(content, height, textInput, key) {
            this.scrollValue = scrollValue
            this.velocity = velocity
            this.button = button
            this.bypassChecks = bypassChecks
            this.showScrollableTipsInList = showScrollableTipsInList
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            this.showScrollbar = showScrollbar
            this.scrollbarTrackColor = scrollbarTrackColor
            this.scrollbarThumbColor = scrollbarThumbColor
        }

        fun filterList(content: Map<Renderable, String?>, textBox: String) =
            filterListBase(content, textBox, text("§cNo search results!"))

        fun filterListMap(content: Map<List<Renderable>, String?>, textBox: String) =
            filterListBase(content, textBox, listOf(text("§cNo search results!")))

        private fun <T> filterListBase(content: Map<T, String?>, textBox: String, empty: T): Set<T> {
            val map = content.filter { it.value?.contains(textBox, ignoreCase = true) != false }
            val set = map.keys.toMutableSet()
            if (map.filterNotNullValues().isEmpty()) {
                if (textBox.isNotEmpty()) {
                    set.add(empty)
                }
            }
            return set
        }

        fun searchableScrollable(
            table: Map<List<Renderable>, String>,
            key: Int,
            lines: Int,
            velocity: Double,
            textInput: TextInput,
            scrollValue: ScrollValue,
            showScrollableTipsInList: Boolean = true,
            asTable: Boolean = true,
        ): Renderable? {
            if (table.isEmpty()) return null
            return if (asTable) {
                val height = RenderableUtils.calculateTableY(table.keys, 0).maxOf { it.value }
                searchableScrollTable(
                    table,
                    key = key,
                    height = lines * height,
                    textInput = textInput,
                    velocity = velocity,
                    scrollValue = scrollValue,
                    showScrollableTipsInList = showScrollableTipsInList,
                )
            } else {
                @Suppress("USELESS_CAST")
                val content = table.mapKeys { horizontal(it.key) as Renderable }
                val height = content.maxOf { it.key.height }
                Renderable.searchableScrollList(content, lines * height, textInput, key) {
                    this.velocity = velocity
                    this.scrollValue = scrollValue
                    this.showScrollableTipsInList = showScrollableTipsInList
                }
            }
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; this.radius = radius; this.smoothness = smoothness; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; fill(color) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideRoundedRect(
            input: Renderable,
            color: Color,
            padding: Int = 2,
            radius: Int = 10,
            smoothness: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            this.padding = padding
            this.radius = radius
            this.smoothness = smoothness
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            fill(color)
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; this.radius = radius; this.smoothness = smoothness; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; " +
                    "fill(backgroundColor); outline(lightColor, darkColor, borderThickness, blur) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideFloatingRectWithBorder(
            input: Renderable,
            backgroundColor: ChromaColour,
            lightColor: ChromaColour,
            darkColor: ChromaColour = lightColor,
            padding: Int = 2,
            radius: Int = 10,
            smoothness: Int = 2,
            borderThickness: Int = 1,
            blur: Float = 0.7f,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            this.padding = padding
            this.radius = radius
            this.smoothness = smoothness
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            fill(backgroundColor)
            outline(lightColor, darkColor, borderThickness, blur)
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; darkRect() }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideDarkRect(
            input: Renderable,
            padding: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            this.padding = padding
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            darkRect()
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; this.radius = radius; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; " +
                    "outline(topOutlineColor, bottomOutlineColor, borderOutlineThickness, blur, aboveContent = true) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideRoundedRectOutline(
            input: Renderable,
            padding: Int = 2,
            radius: Int = 10,
            topOutlineColor: Int,
            bottomOutlineColor: Int,
            borderOutlineThickness: Int,
            blur: Float = 0.7f,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            this.padding = padding
            this.radius = radius
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            outline(topOutlineColor, bottomOutlineColor, borderOutlineThickness, blur, aboveContent = true)
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; this.horizontalAlign = horizontalAlign; " +
                    "this.verticalAlign = verticalAlign; image(texture, alpha, radius, smoothness) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideImage(
            input: Renderable,
            texture: Identifier,
            alpha: Int = 255,
            padding: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
            radius: Int = 0,
            smoothness: Float = 0f,
        ): Renderable = background(input) {
            this.padding = padding
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            image(texture, alpha, radius, smoothness)
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.fixedWidth = width; this.fixedHeight = height; this.padding = padding; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; " +
                    "image(texture, uMin, uMax, vMin, vMax, alpha) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideFixedSizedImage(
            input: Renderable,
            texture: Identifier,
            width: Int = input.width,
            height: Int = input.height,
            alpha: Int = 255,
            padding: Int = 2,
            uMin: Float = 0f,
            uMax: Float = width.toFloat(),
            vMin: Float = 0f,
            vMax: Float = height.toFloat(),
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            fixedWidth = width
            fixedHeight = height
            this.padding = padding
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            image(texture, uMin, uMax, vMin, vMax, alpha)
        }

        @Deprecated(
            "Use Renderable.background instead",
            ReplaceWith(
                "Renderable.background(input) { this.padding = padding; this.radius = radius; this.smoothness = smoothness; " +
                    "this.horizontalAlign = horizontalAlign; this.verticalAlign = verticalAlign; " +
                    "fill(color); outline(topOutlineColor, bottomOutlineColor, borderOutlineThickness, blur) }",
                "at.hannibal2.skyhanni.utils.renderables.decorators.BackgroundRenderable.Companion.background",
            ),
        )
        fun drawInsideRoundedRectWithOutline(
            input: Renderable,
            color: Color,
            padding: Int = 2,
            radius: Int = 10,
            smoothness: Int = 2,
            topOutlineColor: Int,
            bottomOutlineColor: Int,
            borderOutlineThickness: Int,
            blur: Float = 0.7f,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ): Renderable = background(input) {
            this.padding = padding
            this.radius = radius
            this.smoothness = smoothness
            this.horizontalAlign = horizontalAlign
            this.verticalAlign = verticalAlign
            fill(color)
            outline(topOutlineColor, bottomOutlineColor, borderOutlineThickness, blur)
        }
    }
}
