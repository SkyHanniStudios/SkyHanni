package at.hannibal2.skyhanni.utils.renderables


import at.hannibal2.skyhanni.config.core.config.gui.GuiPositionEditor
import at.hannibal2.skyhanni.config.features.skillprogress.SkillProgressBarConfig
import at.hannibal2.skyhanni.data.GuiData
import at.hannibal2.skyhanni.data.HighlightOnHoverSlot
import at.hannibal2.skyhanni.data.RenderData
import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.data.model.TextInput
import at.hannibal2.skyhanni.utils.ColorUtils
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ColorUtils.darker
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ColorUtils.toInt
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.InputKeys
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyClickedThisFrame
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.filterNotNullValues
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.RenderCompat
import at.hannibal2.skyhanni.utils.compat.createResourceLocation
import at.hannibal2.skyhanni.utils.render.ShaderRenderUtils
import at.hannibal2.skyhanni.utils.render.SkyHanniRenderLayers
import at.hannibal2.skyhanni.utils.renderables.Renderable.Companion.clickableAndScrollable
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXAligned
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderXYAligned
import at.hannibal2.skyhanni.utils.renderables.RenderableUtils.renderYAligned
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.table.SearchableScrollTable.Companion.searchableScrollTable
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.placeholder
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import com.mojang.blaze3d.platform.InputConstants
import io.github.notenoughupdates.moulconfig.ChromaColour
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.inventory.SignEditScreen
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import java.awt.Color
import kotlin.math.floor
import kotlin.math.max

@Suppress("TooManyFunctions")
interface Renderable {

    val width: Int
    val height: Int

    val horizontalAlign: HorizontalAlignment
    val verticalAlign: VerticalAlignment

    fun isHovered(mouseOffsetX: Int, mouseOffsetY: Int) = isBoxHovered(mouseOffsetX, width, mouseOffsetY, height)

    fun isBoxHovered(mouseOffsetX: Int, width: Int, mouseOffsetY: Int, height: Int) =
        !hoverSuppressed && currentRenderPassMousePosition?.let { (x, y) ->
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

        const val SCROLLBAR_WIDTH = 7

        private val scrollbarTrackColor: ChromaColour = ChromaColour.fromStaticRGB(40, 40, 60, 200)
        private val scrollbarThumbColor: ChromaColour = ChromaColour.fromStaticRGB(100, 100, 200, 200)

        fun <T> withMousePosition(mousePositionX: Int, mousePositionY: Int, block: () -> T): T {
            val last = currentRenderPassMousePosition
            try {
                currentRenderPassMousePosition = Pair(mousePositionX, mousePositionY)
                return block()
            } finally {
                currentRenderPassMousePosition = last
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

        fun link(text: String, bypassChecks: Boolean = false, onLeftClick: () -> Unit): Renderable =
            link(text(text), onLeftClick, bypassChecks = bypassChecks)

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

        fun link(
            renderable: Renderable,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            highlightsOnHoverSlots: List<Int> = emptyList(),
            condition: () -> Boolean = { true },
            underlineColor: Color = Color.WHITE,
        ): Renderable = clickable(
            hoverable(
                underlined(renderable, underlineColor), renderable, bypassChecks,
                condition = condition,
                highlightsOnHoverSlots = highlightsOnHoverSlots,
            ),
            onLeftClick,
            bypassChecks,
            condition,
        )

        fun clickable(
            text: String,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ) = clickable(text(text), onLeftClick, bypassChecks, condition, tips, onHover)

        fun clickable(
            render: Renderable,
            onLeftClick: () -> Unit,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            tips: List<Any>? = null,
            onHover: (() -> Unit)? = null,
        ) = clickable(render, mapOf(InputKeys.MOUSE_BUTTON_LEFT to onLeftClick), bypassChecks, condition, tips, onHover)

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
        ) = clickable(text(text), onAnyClick, bypassChecks, condition, tips, onHover)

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
        ) = multiClickable(
            tips?.let {
                hoverTips(render, it, bypassChecks = bypassChecks, onHover = onHover ?: {})
            } ?: onHover?.let {
                hoverable(render, render, bypassChecks = bypassChecks, onHover = it)
            } ?: render,
            onAnyClick,
            bypassChecks,
            condition,
        )

        private fun multiClickable(
            render: Renderable,
            onAnyClick: Map<InputConstants.Key, () -> Unit>,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            /**
             * This unit is invoked on 'hover & click' if no keys within [onAnyClick] invoke their unit.
             * This is useful for detecting things like scrolling, which do not have a direct key code to reference.
             *
             * See [clickableAndScrollable] for an example of how this is used.
             */
            nonStandardClick: () -> Unit = {},
        ) = object : Renderable {
            override val width get() = render.width
            override val height get() = render.height
            override val horizontalAlign = render.horizontalAlign
            override val verticalAlign = render.verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                if (isHovered(mouseOffsetX, mouseOffsetY) && condition() && shouldAllowLink(true, bypassChecks)) {
                    handleClickChecks()
                }
                render.render(mouseOffsetX, mouseOffsetY)
            }

            private fun handleClickChecks() {
                var processed = false
                for ((key, onKeyClicked) in onAnyClick) {
                    if (key.isKeyClickedThisFrame()) {
                        onKeyClicked()
                        processed = true
                    }
                }
                if (!processed) nonStandardClick()
            }
        }

        fun clickableAndScrollable(
            render: Renderable,
            onAnyClick: Map<InputConstants.Key, () -> Unit>,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            scrollValue: ScrollValue = ScrollValue(),
        ): Renderable {
            val pureScrollInput = ScrollInput.Companion.PureVertical(scrollValue)

            return multiClickable(
                render = render,
                onAnyClick = onAnyClick,
                bypassChecks = bypassChecks,
                condition = condition,
                nonStandardClick = {
                    pureScrollInput.update(true)
                    when (pureScrollInput.asDirection()) {
                        ScrollInput.ScrollDirection.UP -> onAnyClick[InputKeys.MOUSE_BUTTON_RIGHT]?.invoke()
                        ScrollInput.ScrollDirection.DOWN -> onAnyClick[InputKeys.MOUSE_BUTTON_LEFT]?.invoke()
                        else -> {}
                    }
                    pureScrollInput.dispose()
                },
            )
        }

        fun hoverTips(
            content: Any,
            tips: List<Any>,
            highlightsOnHoverSlots: List<Int> = listOf(),
            stack: SafeItemStack? = null,
            color: LorenzColor? = null,
            spacedTitle: Boolean = false,
            bypassChecks: Boolean = false,
            snapsToTopIfToLong: Boolean = true,
            condition: () -> Boolean = { true },
            onHover: () -> Unit = {},
        ): Renderable = hoverTips(
            content = content,
            tipsProvider = { tips },
            highlightsOnHoverSlots = highlightsOnHoverSlots,
            stack = stack,
            color = color,
            spacedTitle = spacedTitle,
            bypassChecks = bypassChecks,
            snapsToTopIfToLong = snapsToTopIfToLong,
            condition = condition,
            onHover = onHover,
        )

        /**
         * Like [hoverTips] but evaluates the tooltip list lazily on first hover, avoiding
         * the cost of building all tooltips up front when many instances exist simultaneously.
         *
         * @param content The renderable to display (accepts anything [fromAny] accepts).
         * @param tipsProvider Called once on first hover to produce the tooltip lines.
         * @param highlightsOnHoverSlots Inventory slot indices to highlight while hovered.
         * @param stack Optional item stack to render alongside the tooltip.
         * @param color Optional border color for the tooltip.
         * @param spacedTitle Whether to add extra space after the first tooltip line.
         * @param bypassChecks Skip the normal link-allow checks.
         * @param snapsToTopIfToLong Snap the tooltip to the top of the screen if it overflows.
         * @param condition Extra guard evaluated each frame; tooltip only shows when true.
         * @param onHover Called each frame while the element is hovered.
         */
        fun hoverTips(
            content: Any,
            tipsProvider: () -> List<Any>,
            highlightsOnHoverSlots: List<Int> = listOf(),
            stack: SafeItemStack? = null,
            color: LorenzColor? = null,
            spacedTitle: Boolean = false,
            bypassChecks: Boolean = false,
            snapsToTopIfToLong: Boolean = true,
            condition: () -> Boolean = { true },
            onHover: () -> Unit = {},
        ): Renderable {

            val render = fromAny(content) ?: text("Error")
            return object : Renderable {
                override val width get() = render.width
                override val height get() = render.height
                override val horizontalAlign = render.horizontalAlign
                override val verticalAlign = render.verticalAlign

                val tipsRender by lazy { tipsProvider().mapNotNull { fromAny(it) } }

                override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                    render.render(mouseOffsetX, mouseOffsetY)
                    val pair = Pair(mouseOffsetX, mouseOffsetY)
                    if (isHovered(mouseOffsetX, mouseOffsetY)) {
                        if (condition() && shouldAllowLink(true, bypassChecks)) {
                            onHover.invoke()
                            HighlightOnHoverSlot.currentSlots[pair] = highlightsOnHoverSlots
                            DrawContextUtils.pushPop {
                                RenderableTooltips.setTooltipForRender(
                                    tips = tipsRender,
                                    stack = stack,
                                    borderColor = color,
                                    snapsToTopIfToLong = snapsToTopIfToLong,
                                    spacedTitle = spacedTitle,
                                )
                            }
                        }
                    } else {
                        HighlightOnHoverSlot.currentSlots.remove(pair)
                    }
                }
            }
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

        fun underlined(renderable: Renderable, color: Color = Color.WHITE) = object : Renderable {
            override val width: Int
                get() = renderable.width
            override val height: Int
                get() = renderable.height + 1
            override val horizontalAlign = renderable.horizontalAlign
            override val verticalAlign = renderable.verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                GuiRenderUtils.drawRect(0, height, width, 11, color.rgb)
                renderable.render(mouseOffsetX, mouseOffsetY)
            }
        }

        fun hoverable(
            hovered: Renderable,
            unHovered: Renderable,
            bypassChecks: Boolean = false,
            condition: () -> Boolean = { true },
            highlightsOnHoverSlots: List<Int> = emptyList(),
            onHover: () -> Unit = {},
        ) = object : Renderable {
            override val width = max(hovered.width, unHovered.width)
            override val height = max(hovered.height, unHovered.height)
            override val horizontalAlign get() = if (isHovered) hovered.horizontalAlign else unHovered.horizontalAlign
            override val verticalAlign get() = if (isHovered) hovered.verticalAlign else unHovered.verticalAlign

            var isHovered = false

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                val pair = Pair(mouseOffsetX, mouseOffsetY)
                isHovered = if (isHovered(mouseOffsetX, mouseOffsetY) && condition() && shouldAllowLink(true, bypassChecks)) {
                    onHover()
                    hovered.render(mouseOffsetX, mouseOffsetY)
                    HighlightOnHoverSlot.currentSlots[pair] = highlightsOnHoverSlots
                    true
                } else {
                    unHovered.render(mouseOffsetX, mouseOffsetY)
                    HighlightOnHoverSlot.currentSlots.remove(pair)
                    false
                }
            }
        }

        /** Bottom Layer must be bigger then the top layer */

        /**
         * Render two renderables, one on top of the other.
         * The {bottomLayer} must be bigger then the {topLayer}.
         * @param bottomLayer The renderable that is rendered at the bottom
         * @param topLayer The renderable that is rendered on top of the bottom layer
         * @param blockBottomHover Prevents hovering over the bottom renderable if the top renderable is hovered
         * @param forceBottomRenderFirst forces the bottom layer to be rendered before the top layer, regardless of hover state.
         *  This is useful if the top layer has transparent parts, and you want the bottom layer to be visible through them.
         *  Setting to true is also necessary for rendering items on top of one another, since all items are rendered on the same
         *  frame layer.
         */
        fun doubleLayered(
            bottomLayer: Renderable,
            topLayer: Renderable,
            blockBottomHover: Boolean = true,
            forceBottomRenderFirst: Boolean = false,
        ) = object : Renderable {
            override val width = bottomLayer.width
            override val height = bottomLayer.height
            override val horizontalAlign = bottomLayer.horizontalAlign
            override val verticalAlign = bottomLayer.verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                val (x, y) = if (forceBottomRenderFirst) {
                    RenderableUtils.calculateAlignmentXOffset(topLayer, width) to
                        RenderableUtils.calculateAlignmentYOffset(topLayer, height)
                } else topLayer.renderXYAligned(mouseOffsetX, mouseOffsetY, width, height)

                val topLayerHovered = topLayer.isHovered(mouseOffsetX + x, mouseOffsetY + y)
                val (nMouseOffsetX, nMouseOffsetY) = if (topLayerHovered && blockBottomHover) {
                    bottomLayer.width + 1 to bottomLayer.height + 1
                } else {
                    mouseOffsetX to mouseOffsetY
                }

                bottomLayer.render(nMouseOffsetX, nMouseOffsetY)
                if (forceBottomRenderFirst) {
                    topLayer.renderXYAligned(mouseOffsetX, mouseOffsetY, width, height)
                }
            }
        }

        /**
         * @param searchPrefix text that is static in front of the textbox
         * @param onUpdateSize function that is called if the size changes (since the search text can get bigger than [content])
         * @param textInput The text input, can be external or internal
         * @param shouldRenderTopElseBottom true == Renders on top, false == Renders at the Bottom
         * @param hideIfNoText hides text box if no input is given
         * @param ySpacing space between the search and [content]
         * @param onHover is triggered if [content] or the text box is hovered
         * @param bypassChecks bypass the [shouldAllowLink] logic
         * @param condition condition to being able to input / [onHover] to trigger
         * @param scale text scale of the textbox
         * @param color color of the textbox
         * @param key event key for the [textInput] to register the event, needs clearing if [textInput] is external, default = 0
         */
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
        ) = object : Renderable {
            val textBoxHeight = (9 * scale).toInt() + 1

            val isTextBoxEmpty get() = textInput.textBox.isEmpty()

            override var width: Int = content.width
            override var height: Int = content.height + if (hideIfNoText && isTextBoxEmpty) 0 else (ySpacing + textBoxHeight)
            override val horizontalAlign = content.horizontalAlign
            override val verticalAlign = content.verticalAlign

            val searchWidth: Int
                get() {
                    val fontRenderer = Minecraft.getInstance().font
                    val string = searchPrefix + textInput.editTextWithAlwaysCarriage()
                    return (fontRenderer.width(string) * scale).toInt() + 1
                }

            init {
                textInput.registerToEvent(key) {
                    var shouldUpdate = false
                    if (hideIfNoText) {
                        if (isTextBoxEmpty) {
                            if (height != content.height) {
                                height = content.height
                                shouldUpdate = true
                            }
                        } else {
                            if (height == content.height) {
                                height = content.height + ySpacing + textBoxHeight
                                shouldUpdate = true
                            }
                        }
                    }
                    val searchWidth = searchWidth
                    if (searchWidth > width) {
                        width = searchWidth
                        shouldUpdate = true
                    } else {
                        if (width > content.width) {
                            width = maxOf(content.width, searchWidth)
                            shouldUpdate = true
                        }
                    }
                    if (shouldUpdate) {
                        onUpdateSize(this)
                    }
                }
            }

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                if (shouldRenderTopElseBottom && !(hideIfNoText && isTextBoxEmpty)) {
                    RenderableUtils.renderString(searchPrefix + textInput.editText(), scale, color)
                    DrawContextUtils.translate(0f, (ySpacing + textBoxHeight).toFloat())
                }
                if (isHovered(mouseOffsetX, mouseOffsetY) && condition() && shouldAllowLink(true, bypassChecks)) {
                    onHover(textInput)
                    textInput.makeActive()
                    textInput.handle()
                    val yOff: Int = if (shouldRenderTopElseBottom) 0 else content.height + ySpacing
                    if (isBoxHovered(mouseOffsetX, width, mouseOffsetY + yOff, textBoxHeight) &&
                        InputKeys.MOUSE_BUTTON_RIGHT.isKeyClickedThisFrame()
                    ) {
                        textInput.clear()
                    }
                } else {
                    textInput.disable()
                }
                if (hideIfNoText && isTextBoxEmpty) {
                    content.render(mouseOffsetX, mouseOffsetY)
                } else if (!shouldRenderTopElseBottom) {
                    content.render(mouseOffsetX, mouseOffsetY)
                    DrawContextUtils.translate(0f, (ySpacing).toFloat())
                    if (!(hideIfNoText && textInput.textBox.isEmpty())) {
                        RenderableUtils.renderString(searchPrefix + textInput.editText(), scale, color)
                    }
                    DrawContextUtils.translate(0f, -(ySpacing).toFloat())
                } else {
                    content.render(mouseOffsetX, mouseOffsetY + textBoxHeight + ySpacing)
                    DrawContextUtils.translate(0f, -(ySpacing + textBoxHeight).toFloat())
                }
            }

        }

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
        ) = object : Renderable {
            override val width = width
            override val height = height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            private val progress = if (texture == null) {
                (1.0 + percent * (width - 2.0)).toInt()
            } else {
                percent.toInt()
            }

            private val color = if (texture == null) {
                ColorUtils.blendRGB(startColor, endColor, percent)
            } else {
                startColor
            }

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                if (texture == null) {
                    GuiRenderUtils.drawRect(0, 0, width, height, 0xFF43464B.toInt())
                    val factor = 0.2
                    val bgColor = if (useChroma) Color.GRAY.darker() else color
                    GuiRenderUtils.drawRect(1, 1, width - 1, height - 1, bgColor.darker(factor).rgb)
                    if (useChroma) {
                        DrawContextUtils.drawContext.fill(SkyHanniRenderLayers.getChromaStandard(), 1, 1, progress, height - 1, color.rgb)
                    } else {
                        GuiRenderUtils.drawRect(1, 1, progress, height - 1, color.rgb)
                    }
                } else {
                    if (texture == SkillProgressBarConfig.TexturedBar.UsedTexture.MATCH_PACK) {
                        DrawContextUtils.drawContext.blitSprite(
                            RenderCompat.getMinecraftGuiTextured(), createResourceLocation("hud/experience_bar_background"),
                            mouseOffsetX, mouseOffsetY, width, height,
                        )
                    } else {
                        DrawContextUtils.drawContext.blit(
                            RenderCompat.getMinecraftGuiTextured(), createResourceLocation(texture.path),
                            mouseOffsetX, mouseOffsetY, 0f, 0f, width, height, 182, 5, 256, 256, -1,
                        )
                    }

                    if (useChroma) {
                        if (texture == SkillProgressBarConfig.TexturedBar.UsedTexture.MATCH_PACK) {
                            DrawContextUtils.drawContext.blitSprite(
                                SkyHanniRenderLayers.getChromaTextured(), createResourceLocation("hud/experience_bar_progress"),
                                width, height, 0, 0, mouseOffsetX, mouseOffsetY, progress, height,
                            )
                        } else {
                            DrawContextUtils.drawContext.blit(
                                SkyHanniRenderLayers.getChromaTextured(), createResourceLocation(texture.path),
                                mouseOffsetX, mouseOffsetY, 0f, 5f, progress, height, progress, 5, 256, 256, -1,
                            )
                        }
                    } else {
                        if (texture == SkillProgressBarConfig.TexturedBar.UsedTexture.MATCH_PACK) {
                            DrawContextUtils.drawContext.blitSprite(
                                RenderCompat.getMinecraftGuiTextured(), createResourceLocation("hud/experience_bar_progress"),
                                width, height, 0, 0, mouseOffsetX, mouseOffsetY, progress, height,
                            )
                        } else {
                            DrawContextUtils.drawContext.blit(
                                RenderCompat.getMinecraftGuiTextured(), createResourceLocation(texture.path),
                                mouseOffsetX, mouseOffsetY, 0f, 5f, progress, height, progress, 5, 256, 256, -1,
                            )
                        }
                    }
                }
            }
        }

        fun Renderable.renderBounds(color: Color = LorenzColor.GREEN.toColor().addAlpha(100)) = object : Renderable {
            override val width = this@renderBounds.width
            override val height = this@renderBounds.height
            override val horizontalAlign = this@renderBounds.horizontalAlign
            override val verticalAlign = this@renderBounds.verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                GuiRenderUtils.drawRect(0, 0, width, height, color.rgb)
                this@renderBounds.render(mouseOffsetX, mouseOffsetY)
            }

        }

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
        ) = object : Renderable {

            var state = startState

            override val width = content.width + padding * 2
            override val height = content.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                if (isHovered(mouseOffsetX, mouseOffsetY) && condition(state) && shouldAllowLink(true, bypassChecks)) {
                    if (button.isKeyClickedThisFrame()) {
                        state = !state
                        onClick(state)
                    }
                    onHover(state)
                    if (state) {
                        GuiRenderUtils.drawFloatingRectLight(0, 0, width, height, true)
                    } else {
                        GuiRenderUtils.drawFloatingRectDark(0, 0, width, height, true)
                    }
                } else {
                    if (state) {
                        GuiRenderUtils.drawFloatingRectLight(0, 0, width, height, false)
                    } else {
                        GuiRenderUtils.drawFloatingRectDark(0, 0, width, height, false)
                    }
                }
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                content.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

        fun fixedSizeLine(
            content: Renderable,
            width: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ) = object : Renderable {
            val render = content

            override val width = width
            override val height = render.height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign
            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                render.renderXAligned(mouseOffsetX, mouseOffsetY, width)
            }
        }

        fun fixedSizeLine(
            content: List<Renderable>,
            width: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ) = object : Renderable {
            val render = content

            override val width = width
            override val height = render.maxOfOrNull { it.height } ?: 0
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            val emptySpace = width - render.sumOf { it.width }
            val spacing = emptySpace / render.size

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                var xOffset = mouseOffsetX
                render.forEach {
                    val x = it.width + spacing
                    it.renderXYAligned(xOffset, mouseOffsetY, x, height)
                    xOffset += x
                    DrawContextUtils.translate(x.toFloat(), 0f)
                }
                DrawContextUtils.translate(-(xOffset - mouseOffsetX).toFloat(), 0f)
            }
        }

        fun fixedSizeColumn(
            content: Renderable,
            height: Int,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ) = object : Renderable {
            val render = content

            override val width = render.width
            override val height = height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign
            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                render.renderYAligned(mouseOffsetX, mouseOffsetY, height)
            }
        }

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
            scrollbarTrackColor: ChromaColour = Companion.scrollbarTrackColor,
            scrollbarThumbColor: ChromaColour = Companion.scrollbarThumbColor,
        ) = object : Renderable {
            private val scrollUpTip = text("§7§oMore items above (scroll)")
            private val scrollDownTip = text("§7§oMore items below (scroll)")

            override val height = height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign
            private val virtualHeight = list.sumOf { it.height }
            override val width = maxOf(list.maxOfOrNull { it.width } ?: 0, scrollDownTip.width, scrollUpTip.width) +
                if (showScrollbar && virtualHeight > height) SCROLLBAR_WIDTH else 0

            private val scroll = ScrollInput.Companion.Vertical(
                scrollValue,
                0,
                virtualHeight - height + if (showScrollableTipsInList && virtualHeight > height) scrollUpTip.height else 0,
                velocity,
                button,
            )

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                scroll.update(
                    isHovered(mouseOffsetX, mouseOffsetY) && shouldAllowLink(true, bypassChecks),
                )

                scrollListRender(
                    mouseOffsetX,
                    mouseOffsetY,
                    height,
                    width,
                    list,
                    scroll,
                    showScrollableTipsInList,
                    scrollUpTip,
                    scrollDownTip,
                    showScrollbar,
                    virtualHeight,
                    scrollbarTrackColor,
                    scrollbarThumbColor,
                )
            }
        }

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
            scrollbarTrackColor: ChromaColour = Companion.scrollbarTrackColor,
            scrollbarThumbColor: ChromaColour = Companion.scrollbarThumbColor,
        ) = object : Renderable {
            private var list: Set<Renderable> = filterList(content, textInput.textBox)

            private val scrollUpTip = text("§7§oMore items above (scroll)")
            private val scrollDownTip = text("§7§oMore items below (scroll)")

            override val height = height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign
            private val virtualHeight get() = list.sumOf { it.height }
            override val width
                get() = maxOf(list.maxOfOrNull { it.width } ?: 0, scrollDownTip.width, scrollUpTip.width) +
                    if (showScrollbar && virtualHeight > height) SCROLLBAR_WIDTH else 0

            private var scroll = createScroll()

            init {
                textInput.registerToEvent(key) {
                    // null = ignored, never filtered
                    list = filterList(content, textInput.textBox)
                    scroll = createScroll()
                }
            }

            private fun createScroll() = ScrollInput.Companion.Vertical(
                scrollValue,
                0,
                virtualHeight - height + if (showScrollableTipsInList && virtualHeight > height) scrollUpTip.height else 0,
                velocity,
                button,
            )

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                scroll.update(
                    isHovered(mouseOffsetX, mouseOffsetY) && shouldAllowLink(true, bypassChecks),
                )

                scrollListRender(
                    mouseOffsetX,
                    mouseOffsetY,
                    height,
                    width,
                    list,
                    scroll,
                    showScrollableTipsInList,
                    scrollUpTip,
                    scrollDownTip,
                    showScrollbar,
                    virtualHeight,
                    scrollbarTrackColor,
                    scrollbarThumbColor,
                )
            }
        }

        private fun scrollListRender(
            mouseOffsetX: Int,
            mouseOffsetY: Int,
            height: Int,
            width: Int,
            list: Collection<Renderable>,
            scroll: ScrollInput.Companion.Vertical,
            showScrollableTipsInList: Boolean,
            scrollUpTip: Renderable,
            scrollDownTip: Renderable,
            showScrollbar: Boolean = false,
            virtualHeight: Int = 0,
            scrollbarTrackColor: ChromaColour = Companion.scrollbarTrackColor,
            scrollbarThumbColor: ChromaColour = Companion.scrollbarThumbColor,
        ) {
            val topTipHeight = if (showScrollableTipsInList && !scroll.atMinimum()) scrollUpTip.height else 0
            val bottomTipHeight = if (showScrollableTipsInList && !scroll.atMaximum()) scrollDownTip.height else 0
            val contentBottom = (height - bottomTipHeight).coerceAtLeast(topTipHeight)
            val contentHeight = contentBottom - topTipHeight

            if (topTipHeight > 0) renderAtY(scrollUpTip, mouseOffsetX, mouseOffsetY, width, 0.0)

            if (contentHeight > 0) {
                val wasHoverSuppressed = hoverSuppressed
                val mouseInContent = currentRenderPassMousePosition?.let { (x, y) ->
                    x - mouseOffsetX in 0 until width && y - mouseOffsetY in topTipHeight until contentBottom
                } ?: false
                GuiRenderUtils.enableScissor(0, topTipHeight, width, contentBottom)
                if (!mouseInContent) hoverSuppressed = true
                try {
                    val scrollOffset = scroll.asDouble()
                    val visibleEnd = scrollOffset + contentHeight
                    var virtualY = 0

                    for (renderable in list) {
                        val renderableEnd = virtualY + renderable.height
                        if (renderableEnd >= scrollOffset && virtualY <= visibleEnd) {
                            val renderY = topTipHeight + virtualY - scrollOffset
                            renderAtY(renderable, mouseOffsetX, mouseOffsetY, width, renderY)
                        }
                        if (virtualY > visibleEnd) {
                            break
                        }
                        virtualY = renderableEnd
                    }
                } finally {
                    hoverSuppressed = wasHoverSuppressed
                    GuiRenderUtils.disableScissor()
                }
            }

            if (bottomTipHeight > 0) {
                renderAtY(scrollDownTip, mouseOffsetX, mouseOffsetY, width, (height - bottomTipHeight).toDouble())
            }

            if (showScrollbar && virtualHeight > height) {
                val barX = width - 4
                val maxScroll = (virtualHeight - height + if (showScrollableTipsInList) scrollUpTip.height else 0)
                    .coerceAtLeast(1)
                    .toFloat()
                val thumbRatio = height.toFloat() / virtualHeight
                val thumbHeight = (thumbRatio * height).toInt().coerceAtLeast(8)
                val localMouse = currentRenderPassMousePosition?.let { (x, y) -> x - mouseOffsetX to y - mouseOffsetY }
                val overTrack = localMouse?.let { (x, y) -> x in (width - SCROLLBAR_WIDTH) until width && y in 0 until height } ?: false
                scroll.updateThumbDrag(
                    localMouse?.second,
                    overTrack,
                    ((scroll.asDouble() / maxScroll) * (height - thumbHeight)).toInt(),
                    thumbHeight,
                    height,
                )
                val thumbY = ((scroll.asDouble() / maxScroll) * (height - thumbHeight)).toInt()
                val trackRgb = scrollbarTrackColor.toColor().rgb
                val thumbRgb = scrollbarThumbColor.toColor().rgb
                ShaderRenderUtils.drawRoundRectDeferred(barX, 0, 4, height, trackRgb, 2, 1f)
                ShaderRenderUtils.drawRoundRectDeferred(barX, thumbY, 4, thumbHeight, thumbRgb, 2, 1f)
            }
        }

        private fun renderAtY(
            renderable: Renderable,
            mouseOffsetX: Int,
            mouseOffsetY: Int,
            width: Int,
            y: Double,
        ) {
            DrawContextUtils.translate(0f, y.toFloat())
            renderable.renderXAligned(mouseOffsetX, mouseOffsetY + floor(y).toInt(), width)
            DrawContextUtils.translate(0f, -y.toFloat())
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
                searchableScrollList(
                    content,
                    key = key,
                    height = lines * height,
                    textInput = textInput,
                    velocity = velocity,
                    scrollValue = scrollValue,
                    showScrollableTipsInList = showScrollableTipsInList,
                )
            }
        }

        fun drawInsideRoundedRect(
            input: Renderable,
            color: Color,
            padding: Int = 2,
            radius: Int = 10,
            smoothness: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                ShaderRenderUtils.drawRoundRectDeferred(0, 0, width, height, color.rgb, radius, smoothness.toFloat())
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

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
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                ShaderRenderUtils.drawRoundRectDeferred(0, 0, width, height, backgroundColor.toInt(), radius, smoothness.toFloat())
                ShaderRenderUtils.drawRoundRectOutlineDeferred(
                    0, 0, width, height,
                    lightColor.toInt(),
                    darkColor.toInt(),
                    borderThickness,
                    radius,
                    blur,
                )
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

        fun drawInsideDarkRect(
            input: Renderable,
            padding: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                GuiRenderUtils.drawFloatingRectDark(0, 0, width, height)
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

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
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())

                ShaderRenderUtils.drawRoundRectOutline(
                    0,
                    0,
                    width,
                    height,
                    topOutlineColor,
                    bottomOutlineColor,
                    borderOutlineThickness,
                    radius,
                    blur,
                )
            }
        }

        fun drawInsideImage(
            input: Renderable,
            texture: Identifier,
            alpha: Int = 255,
            padding: Int = 2,
            horizontalAlign: HorizontalAlignment = HorizontalAlignment.LEFT,
            verticalAlign: VerticalAlignment = VerticalAlignment.TOP,
            radius: Int = 0,
            smoothness: Float = 0f,
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                ShaderRenderUtils.drawRoundTexturedRect(
                    0,
                    0,
                    width,
                    height,
                    radius,
                    smoothness,
                    texture = texture,
                    alpha = alpha / 255f,
                )

                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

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
        ) = object : Renderable {
            override val width = width
            override val height = height
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                GuiRenderUtils.drawTexturedRect(0, 0, width, height, uMin, uMax, vMin, vMax, texture, alpha / 255f)

                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }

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
        ) = object : Renderable {
            override val width = input.width + padding * 2
            override val height = input.height + padding * 2
            override val horizontalAlign = horizontalAlign
            override val verticalAlign = verticalAlign

            override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
                ShaderRenderUtils.drawRoundRectDeferred(0, 0, width, height, color.rgb, radius, smoothness.toFloat())
                ShaderRenderUtils.drawRoundRectOutlineDeferred(
                    0,
                    0,
                    width,
                    height,
                    topOutlineColor,
                    bottomOutlineColor,
                    borderOutlineThickness,
                    radius,
                    blur,
                )
                DrawContextUtils.translate(padding.toFloat(), padding.toFloat())
                input.render(mouseOffsetX + padding, mouseOffsetY + padding)
                DrawContextUtils.translate(-padding.toFloat(), -padding.toFloat())
            }
        }
    }
}
