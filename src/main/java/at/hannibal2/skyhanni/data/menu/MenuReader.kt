package at.hannibal2.skyhanni.data.menu

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.data.MinecraftData
import at.hannibal2.skyhanni.data.OtherInventoryData
import at.hannibal2.skyhanni.events.menu.MenuChangedEvent
import at.hannibal2.skyhanni.events.menu.MenuClosedEvent
import at.hannibal2.skyhanni.events.menu.MenuOpenedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketSentEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainForEach
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.orNull
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.collections.take

/**
 * A menu item with its live stack. Two are equal when their recorded data is equal.
 */
class MenuItem(val stack: SafeItemStack, val recorded: RecordedItem) {
    override fun equals(other: Any?): Boolean = other is MenuItem && other.recorded == recorded
    override fun hashCode(): Int = recorded.hashCode()
}

/**
 * Reads the open menu packet by packet. Input queues on the packet thread and is reduced on the main thread at the next tick.
 */
@SkyHanniModule
object MenuReader {

    private data class StampedInput(val input: MenuInput<SafeItemStack>, val clientTick: Int, val serverTick: Int)

    private val queue = ConcurrentLinkedQueue<StampedInput>()
    private val conditions = mutableListOf<() -> Boolean>()
    private var state = MenuState<MenuItem>()

    @Volatile
    private var active = false

    val current: MenuSnapshot<MenuItem>? get() = if (state.opened) state.snapshot else null

    fun enableWhile(condition: () -> Boolean) {
        conditions += condition
    }

    @HandleEvent
    private fun onPacketReceived(event: PacketReceivedEvent) {
        if (!active) return
        val input = when (val packet = event.packet) {
            is ClientboundOpenScreenPacket -> packet.toInput() ?: return
            is ClientboundContainerSetContentPacket -> MenuInput.Content(packet.containerId, packet.items.map { it.orNull() })
            is ClientboundContainerSetSlotPacket -> MenuInput.Slot(packet.containerId, packet.slot, packet.item.orNull())
            is ClientboundContainerClosePacket -> MenuInput.Close
            else -> return
        }
        enqueue(input)
    }

    @HandleEvent
    private fun onPacketSent(event: PacketSentEvent) {
        if (active && event.packet is ServerboundContainerClosePacket) enqueue(MenuInput.Close)
    }

    @HandleEvent
    private fun onWorldChange() {
        if (active) enqueue(MenuInput.Close)
    }

    @HandleEvent
    private fun onTick() {
        val enabled = conditions.any { it() }
        if (active && !enabled) enqueue(MenuInput.Close)
        active = enabled
        queue.drainForEach { (input, clientTick, serverTick) ->
            runCatching {
                val [next, outputs] = state.reduce(input.toMenuItems(), clientTick, serverTick)
                state = next
                outputs.forEach { it.toEvent().post() }
            }.onFailure {
                ErrorManager.logErrorWithData(it, "Menu reader failed on an input", "input" to input, "title" to state.snapshot?.title)
            }
        }
    }

    private fun enqueue(input: MenuInput<SafeItemStack>) {
        queue += StampedInput(input, ClientEvents.totalTicks, MinecraftData.totalServerTicks)
    }

    private fun slotCountOf(windowId: Int): Int = state.snapshot?.takeIf { it.windowId == windowId }?.slotCount ?: 0

    private fun ClientboundOpenScreenPacket.toInput(): MenuInput.Open? {
        val slotCount = OtherInventoryData.slotCountMap[type] ?: return null
        val menuType = BuiltInRegistries.MENU.getKey(type)?.path.orEmpty()
        return MenuInput.Open(containerId, title.unformattedTextCompat(), menuType, slotCount)
    }

    private fun MenuInput<SafeItemStack>.toMenuItems(): MenuInput<MenuItem> = when (this) {
        is MenuInput.Open -> this
        MenuInput.Close -> MenuInput.Close
        is MenuInput.Content -> MenuInput.Content(
            windowId,
            items.take(slotCountOf(windowId)).mapIndexed { slot, stack -> stack?.toMenuItem(slot) },
        )
        is MenuInput.Slot -> MenuInput.Slot(windowId, slot, item?.takeIf { slot in 0 until slotCountOf(windowId) }?.toMenuItem(slot))
    }

    private fun SafeItemStack.toMenuItem(slot: Int) = MenuItem(this, RecordedItem.from(slot, this))

    private fun MenuOutput<MenuItem>.toEvent(): SkyHanniEvent = when (this) {
        is MenuOutput.Opened -> MenuOpenedEvent(snapshot)
        is MenuOutput.Changed -> MenuChangedEvent(record, snapshot)
        is MenuOutput.Closed -> MenuClosedEvent(snapshot)
    }
}
