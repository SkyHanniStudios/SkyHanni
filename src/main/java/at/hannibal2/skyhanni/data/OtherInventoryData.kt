package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.menu.MenuInput
import at.hannibal2.skyhanni.data.menu.MenuReader
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.events.InventoryUpdatedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketSentEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.isNotEmpty
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.orNull
import at.hannibal2.skyhanni.utils.compat.unformattedTextCompat
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket
import net.minecraft.world.inventory.MenuType

@SkyHanniModule
object OtherInventoryData {

    private var currentInventory: Inventory? = null
    private var acceptItems = false
    private var lateEvent: InventoryUpdatedEvent? = null

    val currentInventoryName: String
        get() = currentInventory?.title.orEmpty()

    @HandleEvent
    private fun onCloseWindow(event: GuiContainerEvent.CloseWindowEvent) {
        close()
    }

    @HandleEvent
    private fun onPacketSent(event: PacketSentEvent) {
        if (event.packet is ServerboundContainerClosePacket) {
            close()
        }
    }

    fun close(title: String = currentInventoryName, reopenSameName: Boolean = false) {
        // handlers reset their state on the close event, a queued update would arrive after that
        lateEvent = null
        InventoryCloseEvent(title, reopenSameName).post()
        currentInventory = null
        MenuReader.enqueue(MenuInput.Close)
    }

    @HandleEvent
    private fun onTick() {
        lateEvent?.let {
            it.post()
            lateEvent = null
        }
    }

    private val slotCountMap = mapOf(
        MenuType.ANVIL to 3,
        MenuType.BEACON to 1,
        MenuType.BLAST_FURNACE to 3,
        MenuType.BREWING_STAND to 5,
        MenuType.CARTOGRAPHY_TABLE to 2,
        MenuType.CRAFTING to 9,
        MenuType.CRAFTER_3x3 to 9,
        MenuType.ENCHANTMENT to 2,
        MenuType.FURNACE to 3,
        MenuType.GENERIC_3x3 to 9,
        MenuType.GENERIC_9x1 to 9,
        MenuType.GENERIC_9x2 to 18,
        MenuType.GENERIC_9x3 to 27,
        MenuType.GENERIC_9x4 to 36,
        MenuType.GENERIC_9x5 to 45,
        MenuType.GENERIC_9x6 to 54,
        MenuType.GRINDSTONE to 3,
        MenuType.HOPPER to 5,
        MenuType.LECTERN to 1,
        MenuType.LOOM to 3,
        MenuType.MERCHANT to 3,
        MenuType.SHULKER_BOX to 27,
        MenuType.SMITHING to 3,
        MenuType.SMOKER to 3,
        MenuType.STONECUTTER to 1,
    )

    @HandleEvent
    private fun onInventoryDataReceiveEvent(event: PacketReceivedEvent) {
        val packet = event.packet

        if (packet is ClientboundContainerClosePacket) {
            close()
        }

        if (packet is ClientboundOpenScreenPacket) {
            val title = packet.title.unformattedTextCompat()
            val windowId = packet.containerId
            val handlerType = packet.type
            val slotCount = slotCountMap[handlerType] ?: ErrorManager.skyHanniError("Unknown screen handler type!", "screenName" to title)
            close(reopenSameName = title == currentInventory?.title)

            currentInventory = Inventory(windowId, title, slotCount)
            acceptItems = true
            val menuType = BuiltInRegistries.MENU.getKey(handlerType)?.path.orEmpty()
            MenuReader.enqueue(MenuInput.Open(windowId, title, menuType, slotCount))
        }

        if (packet is ClientboundContainerSetContentPacket) {
            MenuReader.enqueue(MenuInput.Content(packet.containerId, packet.items.map { it.orNull()?.copy() }))
            if (!acceptItems) {
                currentInventory?.let {
                    if (it.windowId != packet.containerId) return
                    it.items.clear()
                    packet.items.take(it.slotCount).forEachIndexed { slot, itemStack ->
                        if (itemStack.isNotEmpty()) {
                            it.items[slot] = itemStack
                        }
                    }
                    lateEvent = InventoryUpdatedEvent(it)
                }
                return
            }
            currentInventory?.let {
                if (it.windowId != packet.containerId) return
                packet.items.take(it.slotCount).forEachIndexed { slot, itemStack ->
                    if (itemStack.isNotEmpty()) {
                        it.items[slot] = itemStack
                    }
                }
                done(it)
            }
        }

        if (packet is ClientboundContainerSetSlotPacket) {
            MenuReader.enqueue(MenuInput.Slot(packet.containerId, packet.slot, packet.item.orNull()?.copy()))
            if (!acceptItems) {
                currentInventory?.let {
                    if (it.windowId != packet.containerId) return

                    val slot = packet.slot
                    if (slot < it.slotCount) {
                        val itemStack = packet.item
                        if (itemStack.isNotEmpty()) {
                            it.items[slot] = itemStack
                            lateEvent = InventoryUpdatedEvent(it)
                        } else if (it.items.remove(slot) != null) {
                            lateEvent = InventoryUpdatedEvent(it)
                        }
                    }
                }
                return
            }
            currentInventory?.let {
                if (it.windowId != packet.containerId) return

                val slot = packet.slot
                if (slot < it.slotCount) {
                    val itemStack = packet.item
                    if (itemStack.isNotEmpty()) {
                        it.items[slot] = itemStack
                    } else {
                        it.items.remove(slot)
                    }
                } else {
                    done(it)
                    return
                }
                if (it.items.size == it.slotCount) {
                    done(it)
                }
            }
        }
    }

    private fun done(inventory: Inventory) {
        InventoryFullyOpenedEvent(inventory).post()
        inventory.fullyOpenedOnce = true
        InventoryUpdatedEvent(inventory).post()
        acceptItems = false
    }

    class Inventory(
        val windowId: Int,
        val title: String,
        val slotCount: Int,
        val items: MutableMap<Int, SafeItemStack> = mutableMapOf(),
        var fullyOpenedOnce: Boolean = false,
    )
}
