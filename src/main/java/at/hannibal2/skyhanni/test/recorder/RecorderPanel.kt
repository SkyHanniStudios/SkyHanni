package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.menu.MenuItem
import at.hannibal2.skyhanni.data.menu.MenuSnapshot
import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.menu.MenuChangedEvent
import at.hannibal2.skyhanni.events.menu.MenuOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.NeuItems
import at.hannibal2.skyhanni.utils.RenderUtils.VerticalAlignment
import at.hannibal2.skyhanni.utils.RenderUtils.highlight
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.compat.SkyHanniScreenTheme
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.SEARCH_PREFIX
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.SearchTextInput
import at.hannibal2.skyhanni.utils.renderables.container.HorizontalContainerRenderable.Companion.horizontal
import at.hannibal2.skyhanni.utils.renderables.container.VerticalContainerRenderable.Companion.vertical
import at.hannibal2.skyhanni.utils.renderables.decorators.RenderableDecoratorOnlyRender
import at.hannibal2.skyhanni.utils.renderables.primitives.ItemStackRenderable.Companion.item
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.client.Minecraft
import java.awt.Color
import kotlin.time.Duration.Companion.seconds

/**
 * The recorder panel: the recordable items of the open menu, with the recorded variants nested under the selected one.
 * Drawn by [RecorderContainerScreen] at the configured position.
 */
@SkyHanniModule
object RecorderPanel {

    private class Row(val item: MenuItem, val classification: Classification) {
        val recorded: RecordedItem get() = item.recorded
        val variants: List<VariantStatus> get() = SubjectStatus.variants(recorded, classification)
    }

    private class VariantList(override val root: Renderable, var hovered: Boolean) : RenderableDecoratorOnlyRender {
        override fun render(mouseOffsetX: Int, mouseOffsetY: Int) {
            hovered = isHovered(mouseOffsetX, mouseOffsetY)
            root.render(mouseOffsetX, mouseOffsetY)
        }
    }

    private const val LINE_WIDTH = 240
    private const val MIN_LIST_HEIGHT = 80
    private const val RESERVED_HEIGHT = 110
    private const val PADDING = 6
    private const val LINE_SPACING = 2
    private const val COLUMN_SPACING = 8
    private const val FLOW_SPACING = 4
    private const val ROW_PADDING = 3
    private const val ROW_RADIUS = 4
    private const val NESTED_INDENT = 16
    private const val NESTED_VISIBLE = 5
    private const val ICON_SCALE = 2

    private val config get() = DevApi.config.devTool.recorder
    private val textInput = SearchTextInput()
    private val listScroll = ScrollValue()
    private val background = LorenzColor.DARK_GRAY.toColor().darker().darker()
    private val outline = LorenzColor.DARK_GRAY.toColor().brighter().rgb
    private val selectedColor = LorenzColor.GREEN.addOpacity(90)
    private val hoverColor = LorenzColor.WHITE.addOpacity(50)
    private val idleColor = Color(0, 0, 0, 0)
    private val confirmTime = 5.seconds

    private var rows: List<Row> = emptyList()
    private var kindFilter: String? = null
    private var missingOnly = false
    private var selectedSlot: Int? = null
    private var variantScroll = ScrollValue()
    private var variantList: VariantList? = null
    private var pendingConfirm: String? = null
    private var confirmExpiry = SimpleTimeMark.farPast()
    private var lastHeight = 0
    private var dirty = true
    private var cached: Renderable? = null

    fun markDirty() {
        dirty = true
    }

    fun render(maxHeight: Int) {
        if (rows.isEmpty()) return
        if (dirty || maxHeight != lastHeight) {
            dirty = false
            lastHeight = maxHeight
            cached = build(maxHeight - PADDING * 2)
        }
        cached?.let { config.position.renderRenderable(it, posLabel = "Recorder") }
    }

    @HandleEvent
    private fun onMenuOpened(event: MenuOpenedEvent) {
        selectedSlot = null
        kindFilter = null
        classify(event.snapshot)
    }

    @HandleEvent
    private fun onMenuChanged(event: MenuChangedEvent) {
        if (event.record.changes.isNotEmpty()) classify(event.snapshot)
    }

    @HandleEvent
    private fun onMenuClosed() {
        rows = emptyList()
        cached = null
        selectedSlot = null
    }

    @HandleEvent
    private fun onSecondPassed() {
        dirty = true
    }

    @HandleEvent
    private fun onBackgroundDrawn(event: GuiContainerEvent.BackgroundDrawnEvent) {
        if (event.gui !is RecorderContainerScreen) return
        val slot = selectedSlot ?: return
        event.container.slots.firstOrNull { it.index == slot }?.highlight(LorenzColor.YELLOW)
    }

    private fun classify(snapshot: MenuSnapshot<MenuItem>) {
        rows = snapshot.orderedItems.filter { SkinRecordType.isPreviewable(it.recorded) }.mapNotNull { item ->
            RecordTypes.classify(item.recorded)?.let { Row(item, it) }
        }
        kindFilter = kindFilter.takeIf { kind -> rows.any { it.classification.kind == kind } }
        dirty = true
    }

    private fun select(slot: Int) {
        selectedSlot = if (slot == selectedSlot) null else slot
        variantScroll = ScrollValue()
        dirty = true
    }

    private fun Row.isVisible(): Boolean = (kindFilter == null || classification.kind == kindFilter) &&
        (!missingOnly || SubjectStatus.isMissing(recorded, classification))

    private fun build(innerHeight: Int): Renderable {
        val list = listLines((innerHeight - RESERVED_HEIGHT).coerceAtLeast(MIN_LIST_HEIGHT))
        val lines = buildList {
            addAll(list)
            add(line("§e§lActions"))
            addAll(flow(actionButtons(), maxOf(LINE_WIDTH, list.maxOf { it.width })))
        }
        return Renderable.drawInsideRoundedRectWithOutline(
            Renderable.vertical(lines, spacing = LINE_SPACING),
            color = background,
            padding = PADDING,
            topOutlineColor = outline,
            bottomOutlineColor = outline,
            borderOutlineThickness = 2,
        )
    }

    private fun line(text: String): Renderable = Renderable.text(Minecraft.getInstance().font.plainSubstrByWidth(text, LINE_WIDTH))

    private fun button(label: String, onClick: () -> Unit): Renderable = SkyHanniScreenTheme.buildButton(label, onClick)

    private fun centered(content: Renderable, width: Int = content.width): Renderable =
        Renderable.fixedSizeLine(content, width, verticalAlign = VerticalAlignment.CENTER)

    private fun gap(width: Int): Renderable = Renderable.fixedSizeLine(Renderable.text(""), width)

    private fun flow(items: List<Renderable>, width: Int): List<Renderable> {
        val flowRows = mutableListOf(mutableListOf<Renderable>())
        for (item in items) {
            val used = flowRows.last().sumOf { it.width + FLOW_SPACING }
            if (used > 0 && used + item.width > width) flowRows.add(mutableListOf())
            flowRows.last().add(item)
        }
        return flowRows.map { Renderable.horizontal(it, spacing = FLOW_SPACING) }
    }

    private fun listLines(listHeight: Int): List<Renderable> = buildList {
        val visible = rows.filter { it.isVisible() }
        add(line(title(visible.size)))
        if (selectedSlot == null) add(line("§7Click a row to see what is recorded."))
        if (visible.isEmpty()) add(line("§7Nothing matches the filters.")) else addAll(table(visible, listHeight))
        add(Renderable.horizontal(listOf(kindButton(), missingButton()), spacing = FLOW_SPACING))
    }

    private fun title(visible: Int): String {
        if (kindFilter == null && !missingOnly) return "§e§lRecorder §7${rows.size} items"
        val missing = if (missingOnly) "missing " else ""
        return "§e§lRecorder §f$visible §7$missing${kindFilter ?: "items"} §8of ${rows.size}"
    }

    private fun table(visible: List<Row>, listHeight: Int): List<Renderable> {
        val header = listOf("", "Name", "Done").map { Renderable.text("§7$it") }
        val cells = visible.map { cells(it) }
        val widths = header.indices.map { column -> maxOf(header[column].width, cells.maxOf { it[column].width }) }
        val wasHovered = variantList?.hovered == true
        variantList = null
        val content = buildMap<Renderable, String> {
            for ((row, rowCells) in visible.zip(cells)) {
                val search = "${row.recorded.cleanName} ${row.classification.kind}"
                this[listRow(row, alignedRow(rowCells, widths))] = search
                if (row.recorded.slot == selectedSlot) this[nested(row, wasHovered)] = search
            }
        }
        val scrolls = content.keys.sumOf { it.height } > listHeight
        val list = Renderable.searchableScrollList(
            content,
            height = if (scrolls) listHeight else content.keys.sumOf { it.height },
            scrollValue = listScroll,
            velocity = 15.0,
            textInput = textInput,
            key = 1,
            bypassChecks = true,
            showScrollbar = true,
            scrollbarOnLeft = true,
            condition = { variantList?.hovered != true },
        )
        val searchable = Renderable.searchBox(list, SEARCH_PREFIX, onUpdateSize = {}, textInput = textInput, bypassChecks = true, key = 0)
        val headerGap = ROW_PADDING + if (scrolls) Renderable.SCROLLBAR_WIDTH else 0
        return listOf(Renderable.horizontal(listOf(gap(headerGap), alignedRow(header, widths))), searchable)
    }

    private fun alignedRow(cells: List<Renderable>, widths: List<Int>): Renderable =
        Renderable.horizontal(cells.mapIndexed { column, cell -> centered(cell, widths[column]) }, spacing = COLUMN_SPACING)

    private fun framed(content: Renderable, color: Color): Renderable =
        Renderable.drawInsideRoundedRect(content, color, padding = ROW_PADDING, radius = ROW_RADIUS)

    private fun listRow(row: Row, content: Renderable): Renderable {
        val shown = if (row.recorded.slot == selectedSlot) framed(content, selectedColor)
        else Renderable.hoverable(framed(content, hoverColor), framed(content, idleColor), bypassChecks = true)
        return Renderable.clickable(shown, onLeftClick = { select(row.recorded.slot) }, tips = tooltip(row), bypassChecks = true)
    }

    private fun cells(row: Row): List<Renderable> = listOf(
        Renderable.item(row.item.stack) { scale = NeuItems.ITEM_FONT_SIZE * ICON_SCALE },
        Renderable.text(row.recorded.displayName),
        Renderable.text(SubjectStatus.summary(row.recorded, row.classification)),
    )

    private fun tooltip(row: Row): List<String> = listOf(
        row.recorded.displayName,
        "§7${row.classification.kind}",
        "§7Recorded §f${row.variants.count { it.sure >= 1.0 }}§7 of §f${row.classification.variantCount}",
        "",
        "§eClick to see what is recorded.",
    )

    private fun nested(row: Row, wasHovered: Boolean): Renderable {
        val lines = row.variants.map { variantRow(it) }.ifEmpty { listOf(line("§7Nothing recorded yet. Preview it to record.")) }
        if (lines.size <= NESTED_VISIBLE) return Renderable.horizontal(listOf(gap(NESTED_INDENT), Renderable.vertical(lines)))
        val height = lines.take(NESTED_VISIBLE).sumOf { it.height }
        val scrolling = SkyHanniScreenTheme.scrollList(lines, height, variantScroll, velocity = 15.0, bypassChecks = true)
        val list = VariantList(scrolling, wasHovered)
        variantList = list
        return Renderable.horizontal(listOf(gap(NESTED_INDENT), list))
    }

    private fun variantRow(variant: VariantStatus): Renderable {
        val name = if (variant.name == RecordSubject.NO_VARIANT) "Animation" else variant.name
        val done = variant.sure >= 1.0
        val state = if (done) "§aRecorded" else "§e${SubjectStatus.percent(variant.sure)}"
        val tip = if (done) "§aFully recorded." else "§ePreview this variant again to finish it."
        val cells = listOfNotNull(variant.preview, centered(Renderable.text("§b$name $state")))
        return Renderable.hoverTips(Renderable.horizontal(cells, spacing = FLOW_SPACING), listOf("§b$name", tip), bypassChecks = true)
    }

    private fun kindButton() = button("§7Kind: §b${kindFilter ?: "All"}") {
        val kinds = rows.map { it.classification.kind }.distinct()
        kindFilter = kinds.getOrNull(kinds.indexOf(kindFilter) + 1)
        dirty = true
    }

    private fun missingButton() = button("§7Missing only: ${if (missingOnly) "§aOn" else "§cOff"}") {
        missingOnly = !missingOnly
        dirty = true
    }

    private fun actionButtons(): List<Renderable> = listOf(
        confirmButton(
            "New session",
            listOf("§7Starts a fresh recorder session.", "§cDrops what this session recorded and has not saved to disk."),
        ) { newSession() },
        actionButton("Dump menu", listOf("§7Writes the open menu and its changes into the session.")) {
            report(RecorderSessions.dumpMenu(), "Open menu written into the recorder session.")
        },
        actionButton("Dump session", listOf("§7Saves the menus and clicks of this session to the recorder file now.")) {
            report(RecorderSessions.dumpSession(), "Recorder session saved.")
        },
        confirmButton("Clear disk", listOf("§7Deletes every recording saved on disk.", "§cThis cannot be undone.")) { clearDisk() },
    )

    private fun actionButton(label: String, tips: List<String>, onClick: () -> Unit): Renderable =
        Renderable.hoverTips(button(label, onClick), tips, bypassChecks = true)

    private fun confirmButton(label: String, tips: List<String>, action: () -> Unit): Renderable {
        val confirming = pendingConfirm == label && !confirmExpiry.isInPast()
        return actionButton(if (confirming) "§cClick again to confirm" else label, tips) {
            if (confirming) action() else confirmExpiry = SimpleTimeMark.now() + confirmTime
            pendingConfirm = if (confirming) null else label
            dirty = true
        }
    }

    private fun clearDisk() {
        ChatUtils.chat("Dropped §b${SubjectRecorder.clearStored()}§e recorded subjects from disk.")
    }

    private fun report(done: Boolean, message: String) {
        if (done) ChatUtils.chat(message) else ChatUtils.userError("Nothing to dump. A session has to run, and a menu has to be open.")
    }

    private fun newSession() {
        RecorderSessions.start()
        ChatUtils.chat("New recorder session.")
    }
}
