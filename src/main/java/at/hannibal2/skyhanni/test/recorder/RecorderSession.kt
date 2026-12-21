package at.hannibal2.skyhanni.test.recorder

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.data.menu.MenuChangeRecord
import at.hannibal2.skyhanni.data.menu.MenuItem
import at.hannibal2.skyhanni.data.menu.MenuReader
import at.hannibal2.skyhanni.data.menu.MenuSlotChange
import at.hannibal2.skyhanni.data.menu.MenuSnapshot
import at.hannibal2.skyhanni.data.menu.RecordedItem
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.MouseClickType
import at.hannibal2.skyhanni.events.menu.MenuChangedEvent
import at.hannibal2.skyhanni.events.menu.MenuOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.ConditionalUtils.afterChange
import at.hannibal2.skyhanni.utils.KSerializable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.isNotEmpty

@KSerializable
data class MenuNode(
    val title: String,
    val menuType: String,
    val slotCount: Int,
    val first: List<RecordedItem>,
    var latest: List<RecordedItem>,
    var changeCount: Int = 0,
    var changes: List<MenuChangeRecord<RecordedItem>>? = null,
) {
    val key: String get() = key(title, menuType)

    companion object {
        fun key(title: String, menuType: String): String = "$title ($menuType)"
    }
}

@KSerializable
data class MenuTransition(val from: String, val slot: Int, val clickType: String, val to: String, val item: RecordedItem? = null)

/**
 * The graph of one recorder session: one node per menu title and type, one transition per click that opened a menu.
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

    fun recordOpen(snapshot: MenuSnapshot<RecordedItem>, tick: Int) {
        val key = MenuNode.key(snapshot.title, snapshot.menuType)
        val items = snapshot.orderedItems
        val node = nodes.getOrPut(key) { MenuNode(snapshot.title, snapshot.menuType, snapshot.slotCount, items, items) }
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

    private const val MAX_OPEN_CHANGES = 500

    private val config get() = DevApi.config.devTool.recorder
    private val storage get() = SkyHanniMod.recorderStorage

    private val openChanges = mutableListOf<MenuChangeRecord<RecordedItem>>()
    private val startListeners = mutableListOf<() -> Unit>()
    private var openFirst: List<RecordedItem> = emptyList()

    var session: RecorderSession? = null
        private set

    val isEnabled: Boolean get() = config.enabled.get()

    init {
        MenuReader.enableWhile { isEnabled }
    }

    fun onStart(listener: () -> Unit) {
        startListeners += listener
    }

    fun start() {
        session = RecorderSession(SimpleTimeMark.now())
        MenuReader.current?.let { session?.recordOpen(it.recorded(), ClientEvents.totalTicks) }
        startListeners.forEach { it() }
    }

    fun stop(): Boolean {
        val current = session ?: return false
        store(current)
        session = null
        save()
        return true
    }

    fun clearStored() {
        storage.sessions.clear()
        save()
    }

    fun dumpMenu(): Boolean {
        val current = session ?: return false
        val snapshot = MenuReader.current ?: return false
        val node = current.openNode ?: return false
        node.latest = snapshot.recorded().orderedItems
        node.changes = openChanges.toList()
        store(current)
        save()
        return true
    }

    fun openStream(): MenuStream? {
        val snapshot = MenuReader.current ?: return null
        return MenuStream(snapshot.title, snapshot.menuType, snapshot.slotCount, openFirst, openChanges.toList())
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

    private fun MenuSnapshot<MenuItem>.recorded(): MenuSnapshot<RecordedItem> =
        MenuSnapshot(windowId, title, menuType, slotCount, items.mapValues { it.value.recorded }, sequence, serverTick)

    private fun MenuChangeRecord<MenuItem>.recorded(): MenuChangeRecord<RecordedItem> = MenuChangeRecord(
        sequence,
        clientTick,
        serverTick,
        full,
        changes.map { MenuSlotChange(it.slot, it.old?.recorded, it.new?.recorded) },
    )

    @HandleEvent
    private fun onConfigLoad() {
        config.enabled.afterChange(init = true) { applyEnabled(this) }
    }

    private fun applyEnabled(enabled: Boolean) {
        if (enabled) {
            if (session == null) start()
            return
        }
        session = null
        openChanges.clear()
    }

    @HandleEvent
    private fun onMenuOpened(event: MenuOpenedEvent) {
        openChanges.clear()
        val snapshot = event.snapshot.recorded()
        openFirst = snapshot.orderedItems
        session?.recordOpen(snapshot, ClientEvents.totalTicks)
    }

    @HandleEvent
    private fun onMenuChanged(event: MenuChangedEvent) {
        openChanges += event.record.recorded()
        openChanges.keepLast(MAX_OPEN_CHANGES)
        session?.recordChange(event.snapshot.recorded().orderedItems)
    }

    @HandleEvent
    private fun onMenuClosed() {
        session?.recordClose()
    }

    @HandleEvent
    private fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        val current = session ?: return
        val slot = event.slotId
        if (slot < 0) return
        val item = MenuReader.current?.items?.get(slot)?.recorded
            ?: event.item?.takeIf { it.isNotEmpty() }?.let { RecordedItem.from(slot, it) }
        val clickType = if (event.mouseType == MouseClickType.OTHER) event.clickType.name else event.mouseType.name
        current.recordClick(slot, clickType, item, ClientEvents.totalTicks)
    }
}
