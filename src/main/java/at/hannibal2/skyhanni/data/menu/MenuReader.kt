package at.hannibal2.skyhanni.data.menu

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.data.MinecraftData
import at.hannibal2.skyhanni.data.OtherInventoryData
import at.hannibal2.skyhanni.events.menu.MenuChangedEvent
import at.hannibal2.skyhanni.events.menu.MenuClosedEvent
import at.hannibal2.skyhanni.events.menu.MenuOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.SafeItemStack

/**
 * Reads the open menu packet by packet from [OtherInventoryData]. Input is reduced in order on the main thread.
 */
@SkyHanniModule
object MenuReader {

    private val conditions = mutableListOf<() -> Boolean>()
    private var state = MenuState<SnapshotItem>()

    @Volatile
    private var active = false

    val current: MenuSnapshot<SnapshotItem>? get() = if (state.opened) state.snapshot else null

    fun enableWhile(condition: () -> Boolean) {
        conditions += condition
    }

    @HandleEvent
    private fun onWorldChange() = enqueue(MenuInput.Close)

    @HandleEvent
    private fun onTick() {
        val enabled = conditions.any { it() }
        if (!enabled) enqueue(MenuInput.Close)
        active = enabled
    }

    internal fun enqueue(input: MenuInput<SafeItemStack>) {
        if (!active) return
        val clientTick = ClientEvents.totalTicks
        val serverTick = MinecraftData.totalServerTicks
        DelayedRun.runNextTickEnd("menu reader input") { process(input, clientTick, serverTick) }
    }

    private fun process(input: MenuInput<SafeItemStack>, clientTick: Int, serverTick: Int) {
        runCatching {
            val [next, outputs] = state.reduce(input.toSnapshotItems(), clientTick, serverTick)
            state = next
            outputs.forEach { it.toEvent().post() }
        }.onFailure {
            ErrorManager.logErrorWithData(it, "Menu reader failed on an input", "input" to input, "title" to state.snapshot?.title)
        }
    }

    private fun slotCountOf(windowId: Int): Int = state.snapshot?.takeIf { it.windowId == windowId }?.slotCount ?: 0

    private fun MenuInput<SafeItemStack>.toSnapshotItems(): MenuInput<SnapshotItem> = when (this) {
        is MenuInput.Open -> this
        MenuInput.Close -> MenuInput.Close
        is MenuInput.Content -> MenuInput.Content(
            windowId,
            items.take(slotCountOf(windowId)).mapIndexed { slot, stack -> stack?.let { SnapshotItem.from(slot, it) } },
        )
        is MenuInput.Slot -> MenuInput.Slot(
            windowId,
            slot,
            item?.takeIf { slot in 0 until slotCountOf(windowId) }?.let { SnapshotItem.from(slot, it) },
        )
    }

    private fun MenuOutput<SnapshotItem>.toEvent(): SkyHanniEvent = when (this) {
        is MenuOutput.Opened -> MenuOpenedEvent(snapshot)
        is MenuOutput.Changed -> MenuChangedEvent(record, snapshot)
        is MenuOutput.Closed -> MenuClosedEvent(snapshot)
    }
}
