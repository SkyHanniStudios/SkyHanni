package at.hannibal2.skyhanni.utils.renderables

import at.hannibal2.skyhanni.utils.DisplayTableEntry
import at.hannibal2.skyhanni.utils.GuiRenderUtils
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.NeuItems.getItemStackOrNull
import at.hannibal2.skyhanni.utils.RenderUtils.HorizontalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.putAt
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable.Companion.hoverTips
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.table.ScrollTableRenderable.Companion.scrollTable
import at.hannibal2.skyhanni.utils.renderables.container.table.TableRenderable.Companion.table
import at.hannibal2.skyhanni.utils.renderables.interactables.CycleButtonRenderable.Companion.cycleButton
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.network.chat.Component
import java.awt.Color
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.reflect.KMutableProperty0

@Suppress("TooManyFunctions", "unused", "MemberVisibilityCanBePrivate")
internal object RenderableUtils {

    fun deferredItemRenderable(stackFactory: () -> SafeItemStack): Renderable =
        Renderable.item(stackFactory) { xSpacing = 0 }

    /** Calculates the relative x position of the columns in a table*/
    fun calculateTableX(content: Collection<List<Renderable?>>, xPadding: Int): List<Int> {
        var index = 0
        return buildList {
            while (true) {
                val x = content.map { it.getOrNull(index) }.takeIf { list -> list.any { it != null } }?.maxOfOrNull {
                    it?.width ?: 0
                }?.let { it + xPadding } ?: break
                add(x)
                index++
            }
        }
    }

    /** Calculates the relative y position of the rows in a table*/
    fun calculateTableY(content: Collection<List<Renderable?>>, yPadding: Int): Map<List<Renderable?>, Int> {
        return content.associateWith { row ->
            (row.maxOfOrNull { it?.height ?: 0 } ?: 0) + yPadding
        }
    }

    /** Calculates the absolute x position of the columns in a table*/
    fun calculateTableXOffsets(content: Collection<Collection<Renderable?>>, xPadding: Int) = run {
        val rows: List<List<Renderable?>> = content.map { it.toList() }
        var buffer = 0
        var index = 0
        buildList {
            add(0)
            while (true) {
                buffer += rows.map { it.getOrNull(index) }.takeIf { list -> list.any { it != null } }?.maxOfOrNull {
                    it?.width ?: 0
                }?.let { it + xPadding } ?: break
                add(buffer)
                index++
            }
            if (this.size == 1) {
                add(xPadding)
            }
        }
    }

    /** Calculates the absolute y position of the rows in a table*/
    fun calculateTableYOffsets(content: Collection<Collection<Renderable?>>, yPadding: Int) = run {
        var buffer = 0
        listOf(0) + (
            content.takeIf { it.isNotEmpty() }?.map { row ->
                buffer += (row.maxOfOrNull { it?.height ?: 0 } ?: 0) + yPadding
                buffer
            } ?: listOf(yPadding)
            )
    }

    fun calculateAlignmentXOffset(width: Int, xSpace: Int, alignment: HorizontalAlignment) = when (alignment) {
        HorizontalAlignment.CENTER -> (xSpace - width) / 2
        HorizontalAlignment.RIGHT -> xSpace - width
        else -> 0
    }

    fun calculateAlignmentYOffset(height: Int, ySpace: Int, alignment: VerticalAlignment) = when (alignment) {
        VerticalAlignment.CENTER -> (ySpace - height) / 2
        VerticalAlignment.BOTTOM -> ySpace - height
        else -> 0
    }

    fun calculateAlignmentXOffset(renderable: Renderable, xSpace: Int) = when (renderable.horizontalAlign) {
        HorizontalAlignment.LEFT -> 0
        HorizontalAlignment.CENTER -> (xSpace - renderable.width) / 2
        HorizontalAlignment.RIGHT -> xSpace - renderable.width
        else -> 0
    }

    fun calculateAlignmentYOffset(renderable: Renderable, ySpace: Int) = when (renderable.verticalAlign) {
        VerticalAlignment.TOP -> 0
        VerticalAlignment.CENTER -> (ySpace - renderable.height) / 2
        VerticalAlignment.BOTTOM -> ySpace - renderable.height
        else -> 0
    }

    fun Renderable.renderAndScale(mouseOffsetX: Int, mouseOffsetY: Int, xSpace: Int, ySpace: Int, padding: Int = 5) {
        val xWithoutPadding = xSpace - padding * 2
        val yWithoutPadding = ySpace - padding * 2

        val xScale = xWithoutPadding / width.toFloat()
        val yScale = yWithoutPadding / height.toFloat()
        val scale = min(xScale, yScale)
        val inverseScale = 1 / scale

        val subWidth = ceil(width * scale).toInt()
        val subHeight = ceil(height * scale).toInt()

        val xOffset = calculateAlignmentXOffset(subWidth, xWithoutPadding, horizontalAlign)
        val yOffset = calculateAlignmentYOffset(subHeight, yWithoutPadding, verticalAlign)

        val xOffsetRender = (xOffset + padding).toFloat()
        val yOffsetRender = (yOffset + padding).toFloat()

        val preScaleMouse = Renderable.currentRenderPassMousePosition ?: (0 to 0)
        try {
            Renderable.currentRenderPassMousePosition =
                ((preScaleMouse.first - padding) * inverseScale).toInt() to ((preScaleMouse.second - padding) * inverseScale).toInt()

            DrawContextUtils.translate(xOffsetRender, yOffsetRender)
            DrawContextUtils.scale(scale, scale)
            render(
                mouseOffsetX + (xOffset * inverseScale).toInt(),
                mouseOffsetY + (yOffset * inverseScale).toInt(),
            )
            DrawContextUtils.scale(inverseScale, inverseScale)
            DrawContextUtils.translate(-xOffsetRender, -yOffsetRender)
        } finally {
            Renderable.currentRenderPassMousePosition = preScaleMouse
        }
    }

    fun Renderable.renderXYAligned(mouseOffsetX: Int, mouseOffsetY: Int, xSpace: Int, ySpace: Int): Pair<Int, Int> {
        val xOffset = calculateAlignmentXOffset(this, xSpace)
        val yOffset = calculateAlignmentYOffset(this, ySpace)
        withOffset(mouseOffsetX, mouseOffsetY, xOffset, yOffset, this::render)
        return xOffset to yOffset
    }

    fun Renderable.renderXAligned(mouseOffsetX: Int, mouseOffsetY: Int, xSpace: Int): Int {
        val xOffset = calculateAlignmentXOffset(this, xSpace)
        withOffset(mouseOffsetX, mouseOffsetY, x = xOffset, block = this::render)
        return xOffset
    }

    fun Renderable.renderYAligned(mouseOffsetX: Int, mouseOffsetY: Int, ySpace: Int): Int {
        val yOffset = calculateAlignmentYOffset(this, ySpace)
        withOffset(mouseOffsetX, mouseOffsetY, y = yOffset, block = this::render)
        return yOffset
    }

    inline fun withOffset(
        mouseOffsetX: Int,
        mouseOffsetY: Int,
        x: Number = 0,
        y: Number = 0,
        block: (mouseOffsetX: Int, mouseOffsetY: Int) -> Unit,
    ) = DrawContextUtils.translated(x, y) {
        block(mouseOffsetX + floor(x.toDouble()).toInt(), mouseOffsetY + floor(y.toDouble()).toInt())
    }

    internal fun renderString(
        text: String,
        scale: Double = 1.0,
        color: Color = Color.WHITE,
        inverseScale: Double = 1 / scale,
    ) {
        DrawContextUtils.translate(1.0, 1.0)
        DrawContextUtils.scale(scale.toFloat(), scale.toFloat())
        GuiRenderUtils.drawString(text, 0f, 0f, color.rgb)
        DrawContextUtils.scale(inverseScale.toFloat(), inverseScale.toFloat())
        DrawContextUtils.translate(-1.0, -1.0)
    }

    internal fun renderString(
        text: Component,
        scale: Double = 1.0,
        color: Color = Color.WHITE,
        inverseScale: Double = 1 / scale,
    ) {
        DrawContextUtils.translate(1.0, 1.0)
        DrawContextUtils.scale(scale.toFloat(), scale.toFloat())
        GuiRenderUtils.drawString(text, 0f, 0f, color.rgb)
        DrawContextUtils.scale(inverseScale.toFloat(), inverseScale.toFloat())
        DrawContextUtils.translate(-1.0, -1.0)
    }

    @Deprecated("Use Renderable.cycleButton with a config block instead")
    fun <T> MutableList<Searchable>.addNullableButton(
        label: String,
        current: T?,
        onChange: (T?) -> Unit,
        universe: List<T?>,
        nullLabel: String,
        enableUniverseScroll: Boolean = true,
    ) {
        add(createNullableButton(label, current, onChange, universe, nullLabel, enableUniverseScroll).toSearchable())
    }

    private fun <T> createNullableButton(
        label: String,
        current: T?,
        onChange: (T?) -> Unit,
        universe: List<T?>,
        nullLabel: String?,
        enableUniverseScroll: Boolean,
    ): Renderable {
        val map = universe.associateWithTo(LinkedHashMap()) { it.toString() }
        if (nullLabel != null) map.putAt(0, null, nullLabel)

        val currentName = map[current] ?: error("unknown entry $current in map")
        return Renderable.cycleButton(label, currentName, map.values.toList()) {
            this.onChange = { newName -> onChange(map.entries.first { it.value == newName }.key) }
            this.enableUniverseScroll = enableUniverseScroll
        }
    }

    @Deprecated("Use Renderable.cycleButton with a config block instead")
    fun MutableList<Searchable>.addButton(
        label: String,
        enabled: String,
        disabled: String,
        config: KMutableProperty0<Boolean>,
        onChange: () -> Unit,
        enableUniverseScroll: Boolean = true,
        scrollValue: ScrollValue = ScrollValue(),
    ) {
        add(createBooleanButton(label, enabled, disabled, config, onChange, enableUniverseScroll, scrollValue).toSearchable())
    }

    @Deprecated("Use Renderable.cycleButton with a config block instead")
    fun <T> MutableList<Searchable>.addButton(
        label: String,
        current: T,
        getName: (T) -> String,
        onChange: (T) -> Unit,
        universe: List<T>,
        enableUniverseScroll: Boolean = true,
    ) {
        val button = Renderable.cycleButton(label, current, universe) {
            this.getName = getName
            this.onChange = onChange
            this.enableUniverseScroll = enableUniverseScroll
        }
        add(button.toSearchable())
    }

    @Deprecated("Use Renderable.cycleButton with a config block instead")
    fun MutableList<Renderable>.addRenderableButton(
        label: String,
        enabled: String,
        disabled: String,
        config: KMutableProperty0<Boolean>,
        onChange: () -> Unit,
        enableUniverseScroll: Boolean = true,
        scrollValue: ScrollValue = ScrollValue(),
    ) {
        add(createBooleanButton(label, enabled, disabled, config, onChange, enableUniverseScroll, scrollValue))
    }

    private fun createBooleanButton(
        label: String,
        enabled: String,
        disabled: String,
        config: KMutableProperty0<Boolean>,
        onChange: () -> Unit,
        enableUniverseScroll: Boolean,
        scrollValue: ScrollValue,
    ): Renderable = Renderable.cycleButton(label, config.get(), listOf(true, false)) {
        getName = { if (it) enabled else disabled }
        this.onChange = {
            config.set(it)
            onChange()
        }
        this.enableUniverseScroll = enableUniverseScroll
        this.scrollValue = scrollValue
    }

    // No lambdas here: callers in other packages cannot access their generated classes.
    @Deprecated("Use Renderable.cycleButton with a config block instead")
    inline fun <reified T : Enum<T>> MutableList<Renderable>.addRenderableButton(
        label: String,
        current: T?,
        noinline getName: ((T) -> String)? = null,
        noinline onChange: (T) -> Unit,
        universe: List<T> = enumValues<T>().toList(),
        enableUniverseScroll: Boolean = true,
        scrollValue: ScrollValue = ScrollValue(),
    ) {
        addRenderableEnumButton(label, current, getName, onChange, universe, enableUniverseScroll, scrollValue)
    }

    private fun <T : Enum<T>> MutableList<Renderable>.addRenderableEnumButton(
        label: String,
        current: T?,
        getName: ((T) -> String)?,
        onChange: (T) -> Unit,
        universe: List<T>,
        enableUniverseScroll: Boolean,
        scrollValue: ScrollValue,
    ) {
        val nameOf: (T) -> String = getName ?: { it.toString() }
        val button = Renderable.cycleButton(label, current, universe) {
            this.getName = { nameOf(it ?: error("it is null in non-nullable getName()")) }
            this.onChange = { onChange(it ?: error("it is null in non-nullable onChange()")) }
            this.enableUniverseScroll = enableUniverseScroll
            this.scrollValue = scrollValue
        }
        add(button)
    }

    // No lambdas here: callers in other packages cannot access their generated classes.
    @Deprecated("Use Renderable.cycleButton with a config block instead")
    inline fun <reified T : Enum<T>> MutableList<Renderable>.addRenderableNullableButton(
        label: String,
        current: T?,
        noinline onChange: (T?) -> Unit,
        universe: List<T?> = enumValues<T>().toList(),
        nullLabel: String? = null,
        enableUniverseScroll: Boolean = true,
    ) {
        addRenderableNullableEnumButton(label, current, onChange, universe, nullLabel, enableUniverseScroll)
    }

    private fun <T : Enum<T>> MutableList<Renderable>.addRenderableNullableEnumButton(
        label: String,
        current: T?,
        onChange: (T?) -> Unit,
        universe: List<T?>,
        nullLabel: String?,
        enableUniverseScroll: Boolean,
    ) {
        add(createNullableButton(label, current, onChange, universe, nullLabel, enableUniverseScroll))
    }

    fun MutableList<Renderable>.addCenteredString(string: String) = addString(string, horizontalAlign = HorizontalAlignment.CENTER)

    fun fillTable(
        data: List<DisplayTableEntry>,
        padding: Int = 1,
        itemScale: Double = NeuItems.ITEM_FONT_SIZE,
    ): Renderable {
        val outerList = constructOuterList(data, itemScale)
        return Renderable.table(outerList, xSpacing = 5, ySpacing = padding)
    }

    fun fillScrollTable(
        data: List<DisplayTableEntry>,
        padding: Int = 1,
        itemScale: Double = NeuItems.ITEM_FONT_SIZE,
        height: Int,
        velocity: Double = 2.0,
    ): Renderable {
        val outerList = constructOuterList(data, itemScale)
        if (outerList.isEmpty()) return Renderable.table(emptyList(), xSpacing = 5, ySpacing = padding)
        return Renderable.scrollTable(outerList, height, xSpacing = 5, ySpacing = padding, velocity = velocity)
    }

    private fun constructOuterList(
        data: List<DisplayTableEntry>,
        itemScale: Double = NeuItems.ITEM_FONT_SIZE,
    ): MutableList<List<Renderable>> {
        val sorted = data.sortedByDescending { it.sort.toDouble() }
        val outerList = mutableListOf<List<Renderable>>()
        for (entry in sorted) {
            val item = entry.item.getItemStackOrNull()?.let {
                Renderable.item(it) { scale = itemScale }
            } ?: continue
            val left = hoverTips(
                entry.left,
                tips = entry.hover,
                highlightsOnHoverSlots = entry.highlightsOnHoverSlots,
            )
            val right = Renderable.text(entry.right)
            outerList.add(listOf(item, left, right))
        }
        return outerList
    }
}

fun MutableList<Renderable>.addLine(builderAction: MutableList<Renderable>.() -> Unit) {
    add(Renderable.horizontal(buildList { builderAction() }))
}

fun MutableList<Renderable>.addLine(tips: List<String>, builderAction: MutableList<Renderable>.() -> Unit) {
    add(hoverTips(Renderable.horizontal(buildList { builderAction() }, 0), tips = tips))
}

@JvmName("stringListToRenderables")
fun List<String>.toRenderables(): List<Renderable> = map { Renderable.text(it) }

@JvmName("componentListToRenderables")
fun List<Component>.toRenderables(): List<Renderable> = map { Renderable.text(it) }
