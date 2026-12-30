package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.events.MouseClickType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.isNotEmpty
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat

@KSerializable
data class MenuNode(
    val title: String,
    val slotCount: Int,
    val first: List<RecordedItem>,
    var latest: List<RecordedItem>,
    var changeCount: Int = 0,
) {
    companion object {
        fun key(title: String, slotCount: Int): String = "$title ($slotCount slots)"
    }
}

@KSerializable
data class MenuTransition(val from: String, val slot: Int, val clickType: String, val to: String, val item: RecordedItem? = null)

/**
 * The graph of one recorder session: one node per menu title and size, one transition per click that opened a menu.
 */
@KSerializable
data class RecorderSession(
    val startedAt: SimpleTimeMark,
    val nodes: MutableMap<String, MenuNode> = mutableMapOf(),
    val transitions: MutableList<MenuTransition> = mutableListOf(),
) {
    private class PendingClick(val from: String, val slot: Int, val clickType: String, val item: RecordedItem?, val tick: Int)

    private var pendingClick: PendingClick? = null
    private var openKey: String? = null

    val openNode: MenuNode? get() = openKey?.let { nodes[it] }

    fun recordClick(slot: Int, clickType: String, item: RecordedItem?, tick: Int) {
        val from = openKey ?: return
        pendingClick = PendingClick(from, slot, clickType, item, tick)
    }

    fun recordOpen(title: String, slotCount: Int, items: List<RecordedItem>, tick: Int) {
        val key = MenuNode.key(title, slotCount)
        val node = nodes.getOrPut(key) { MenuNode(title, slotCount, items, items) }
        node.latest = items
        pendingClick?.let { click ->
            val transition = MenuTransition(click.from, click.slot, click.clickType, key, click.item)
            if (tick - click.tick <= TRANSITION_TICKS && transition !in transitions) transitions += transition
        }
        pendingClick = null
        openKey = key
    }

    fun recordChange(items: List<RecordedItem>) {
        val node = openNode ?: return
        node.latest = items
        node.changeCount++
    }

    fun recordClose() {
        openKey = null
    }

    companion object {
        const val TRANSITION_TICKS = 20
    }
}

@SkyHanniModule
object RecorderSessions {

    private val config get() = DevApi.config.devTool.recorder
    private val storage get() = SkyHanniMod.recorderStorage

    private val startListeners = mutableListOf<() -> Unit>()

    @Volatile
    var session: RecorderSession? = null
        private set

    var openMenu: OpenMenu? = null
        private set

    fun onStart(listener: () -> Unit) {
        startListeners += listener
    }

    fun start() {
        val current = RecorderSession(SimpleTimeMark.now())
        session = current
        openMenu?.let { current.recordOpen(it.title, it.slotCount, it.recordedItems, ClientEvents.totalTicks) }
        startListeners.forEach { it() }
    }

    fun stop() {
        session?.let(::store)
        closeMenu()
        session = null
        save()
    }

    fun clearStored() {
        storage.sessions.clear()
        save()
    }

    fun dumpSession(): Boolean {
        val current = session ?: return false
        store(current)
        SkyHanniMod.configManager.saveConfig(ConfigFileType.RECORDER, "recorder dump", now = true)
        return true
    }

    fun save() {
        SkyHanniMod.configManager.saveConfig(ConfigFileType.RECORDER, "recorder")
    }

    private fun store(current: RecorderSession) {
        val sessions = storage.sessions
        if (sessions.none { it === current }) sessions += current
        sessions.keepLast(config.keptSessions)
    }

    private fun <T> MutableList<T>.keepLast(count: Int) {
        if (size > count) subList(0, size - count).clear()
    }

    private fun updateMenu(menu: OpenMenu, tick: Int) {
        val current = session ?: return
        val previous = openMenu
        val opened = previous?.id != menu.id
        if (!opened && previous?.items == menu.items) return
        openMenu = menu
        if (opened) {
            current.recordOpen(menu.title, menu.slotCount, menu.recordedItems, tick)
            SubjectRecorder.onMenuOpened(menu.recordedItems)
        } else {
            current.recordChange(menu.recordedItems)
        }
        RecorderPanel.showMenu(menu.items.values, opened)
    }

    private fun closeMenu() {
        openMenu = null
        session?.recordClose()
        RecorderPanel.clearMenu()
    }

    private fun queueClose() {
        if (session == null) return
        DelayedRun.runNextTickEnd("recorder menu close") {
            if (MinecraftCompat.screen !is RecorderContainerScreen) closeMenu()
        }
    }

    @HandleEvent
    private fun onInventoryUpdated(event: InventoryUpdatedEvent) {
        if (session == null) return
        val tick = ClientEvents.totalTicks
        val stacks = event.inventoryItems.toSortedMap().mapValues { it.value.copy() }
        DelayedRun.runNextTickEnd("recorder menu update") {
            val items = stacks.mapValues { [slot, stack] -> MenuItem(slot, stack) }
            updateMenu(OpenMenu(event.inventoryId, event.inventoryName, event.inventorySize, items), tick)
        }
    }

    @HandleEvent
    private fun onInventoryClose() = queueClose()

    @HandleEvent
    private fun onWorldChange() = queueClose()

    @HandleEvent
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        val current = session ?: return
        val slot = event.slotId
        if (slot < 0) return
        val item = openMenu?.items?.get(slot)?.recorded
            ?: event.item?.takeIf { it.isNotEmpty() }?.let { RecordedItem.from(slot, it) }
        val clickType = if (event.mouseType == MouseClickType.OTHER) event.clickType.name else event.mouseType.name
        current.recordClick(slot, clickType, item, ClientEvents.totalTicks)
    }
}
