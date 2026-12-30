package at.hannibal2.skyhanni.data.menu

import at.hannibal2.skyhanni.utils.KSerializable

/**
 * One raw input for the open menu, in packet order.
 */
sealed interface MenuInput<out T> {
    data class Open(val windowId: Int, val title: String, val menuType: String, val slotCount: Int) : MenuInput<Nothing>
    data class Content<T>(val windowId: Int, val items: List<T?>) : MenuInput<T>
    data class Slot<T>(val windowId: Int, val slot: Int, val item: T?) : MenuInput<T>
    data object Close : MenuInput<Nothing>
}

@KSerializable
data class MenuSlotChange<T>(val slot: Int, val old: T? = null, val new: T? = null)

@KSerializable
data class MenuChangeRecord<T>(
    val sequence: Int,
    val clientTick: Int,
    val serverTick: Int,
    val full: Boolean,
    val changes: List<MenuSlotChange<T>>,
)

data class InventorySnapshot<T>(val title: String, val slotCount: Int, val items: Map<Int, T>)

data class MenuSnapshot<T>(
    val inventory: InventorySnapshot<T>,
    val windowId: Int,
    val menuType: String,
    val sequence: Int,
    val serverTick: Int,
) {
    val title: String get() = inventory.title
    val slotCount: Int get() = inventory.slotCount
    val items: Map<Int, T> get() = inventory.items
    val orderedItems: List<T> get() = items.entries.sortedBy { it.key }.map { it.value }

    fun next(items: Map<Int, T>, serverTick: Int): MenuSnapshot<T> =
        copy(inventory = inventory.copy(items = items), sequence = sequence + 1, serverTick = serverTick)
}

sealed interface MenuOutput<out T> {
    data class Opened<T>(val snapshot: MenuSnapshot<T>) : MenuOutput<T>
    data class Changed<T>(val record: MenuChangeRecord<T>, val snapshot: MenuSnapshot<T>) : MenuOutput<T>
    data class Closed<T>(val snapshot: MenuSnapshot<T>) : MenuOutput<T>
}

data class MenuStep<T>(val state: MenuState<T>, val outputs: List<MenuOutput<T>>)

/**
 * The open menu as plain data. [reduce] is pure and returns the next state with its outputs.
 */
data class MenuState<T>(val snapshot: MenuSnapshot<T>? = null, val opened: Boolean = false) {

    fun reduce(input: MenuInput<T>, clientTick: Int, serverTick: Int): MenuStep<T> = when (input) {
        is MenuInput.Open -> open(input, serverTick)
        is MenuInput.Content -> content(input, clientTick, serverTick)
        is MenuInput.Slot -> slot(input, clientTick, serverTick)
        MenuInput.Close -> MenuStep(MenuState(), closedOutputs())
    }

    private fun closedOutputs(): List<MenuOutput<T>> =
        if (opened) listOfNotNull(snapshot?.let { MenuOutput.Closed(it) }) else emptyList()

    private fun open(input: MenuInput.Open, serverTick: Int): MenuStep<T> {
        val inventory = InventorySnapshot<T>(input.title, input.slotCount, emptyMap())
        val next = MenuSnapshot(inventory, input.windowId, input.menuType, sequence = 0, serverTick)
        return MenuStep(MenuState(next), closedOutputs())
    }

    private fun content(input: MenuInput.Content<T>, clientTick: Int, serverTick: Int): MenuStep<T> {
        val current = snapshot?.takeIf { it.windowId == input.windowId } ?: return unchanged()
        val items = input.items.take(current.slotCount).mapIndexedNotNull { slot, item -> item?.let { slot to it } }.toMap()
        val next = current.next(items, serverTick)
        if (!opened) return MenuStep(MenuState(next, opened = true), listOf(MenuOutput.Opened(next)))
        val changes = (0 until current.slotCount).map { MenuSlotChange(it, current.items[it], items[it]) }.filter { it.old != it.new }
        return changed(next, MenuChangeRecord(next.sequence, clientTick, serverTick, full = true, changes))
    }

    private fun slot(input: MenuInput.Slot<T>, clientTick: Int, serverTick: Int): MenuStep<T> {
        val current = snapshot?.takeIf { it.windowId == input.windowId } ?: return unchanged()
        if (input.slot !in 0 until current.slotCount) return unchanged()
        val change = MenuSlotChange(input.slot, current.items[input.slot], input.item)
        val items = if (input.item == null) current.items - input.slot else current.items + (input.slot to input.item)
        val next = current.next(items, serverTick)
        if (!opened) return MenuStep(MenuState(next), emptyList())
        val changes = if (change.old == change.new) emptyList() else listOf(change)
        return changed(next, MenuChangeRecord(next.sequence, clientTick, serverTick, full = false, changes))
    }

    private fun changed(next: MenuSnapshot<T>, record: MenuChangeRecord<T>): MenuStep<T> =
        MenuStep(MenuState(next, opened = true), listOf(MenuOutput.Changed(record, next)))

    private fun unchanged(): MenuStep<T> = MenuStep(this, emptyList())
}
