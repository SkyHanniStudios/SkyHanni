package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent
import at.hannibal2.skyhanni.events.OwnInventoryArmorUpdateEvent
import at.hannibal2.skyhanni.events.OwnInventoryItemUpdateEvent
import at.hannibal2.skyhanni.events.OwnInventoryMenuUpdateEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.events.inventory.ItemAddInInventoryEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketSentEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.ItemUtils.repoItemName
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.addOrPut
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.getItemOnCursor
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.player.LocalPlayer
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object OwnInventoryData {

    private var inventorySnapshot = InventorySnapshot()
    private var dirty = false

    /**
     * REGEX-TEST: §aMoved §r§e10 Wheat§r§a from your Sacks to your inventory.
     */
    private val sackToInventoryChatPattern by RepoPattern.pattern(
        "data.owninventory.chat.movedsacktoinventory",
        "§aMoved §r§e\\d* (?<name>.*)§r§a from your Sacks to your inventory.",
    )

    @HandleEvent(priority = HandleEvent.LOW, receiveCancelled = true, onlyOnSkyblock = true)
    fun onItemPickupReceivePacket(event: PacketReceivedEvent) {
        val packet = event.packet
        when (packet) {
            is ClientboundTakeItemEntityPacket -> {
                dirty = true
            }
            is ClientboundContainerSetSlotPacket -> {
                dirty = true

                if (packet.containerId != 0) return

                val slot = packet.slot
                val item = packet.item

                DelayedRun.runNextTick {
                    val internalName = item.getInternalName()
                    when (slot) {
                        in 0..4 -> {} // crafting output+grid
                        in 9..43 -> { // normal items
                            ChatUtils.debug("OwnInventoryItemUpdateEvent: $slot - $item - $internalName")
                            OwnInventoryItemUpdateEvent(item, slot).post()
                        }
                        44 -> { // skyblock menu
                            ChatUtils.debug("OwnInventoryMenuUpdateEvent: $slot - $item - $internalName")
                            OwnInventoryMenuUpdateEvent(item).post()
                        }
                        45 -> {} // offhand
                    }
                }

            }
        }
    }

    @HandleEvent
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<LocalPlayer>) {
        val slot = when (event.equipmentSlot) {
            HEAD -> 5
            CHEST -> 6
            LEGS -> 7
            FEET -> 8
            else -> return
        }
        postArmorUpdate(event.newItemStack ?: return, slot)
    }

    fun postArmorUpdate(stack: SafeItemStack, slot: Int) {
        if (!SkyBlockUtils.inSkyBlock) return
        ChatUtils.debug("OwnInventoryArmorUpdateEvent: $slot - $stack - ${stack.getInternalName()}")
        OwnInventoryArmorUpdateEvent(stack, slot).post()
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onClickEntity(event: PacketSentEvent) {
        val packet = event.packet

        if (packet is ServerboundContainerClickPacket) {
            dirty = true
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        if (inventorySnapshot.isEmpty()) {
            inventorySnapshot = getCurrentItems()
        }

        if (!dirty) return
        dirty = false

        val newSnapshot = getCurrentItems()
        for ([internalName, amount] in calculateAddedItems(inventorySnapshot, newSnapshot)) {
            addItem(internalName, amount)
        }
        inventorySnapshot = newSnapshot
    }

    private fun getCurrentItems(): InventorySnapshot {
        val inventoryItems = mutableMapOf<NeuInternalName, Int>()
        for (itemStack in InventoryUtils.getItemsInOwnInventory()) {
            val internalName = itemStack.getInternalNameOrNull() ?: continue
            inventoryItems.addOrPut(internalName, itemStack.count)
        }

        val armorItems = mutableMapOf<NeuInternalName, Int>()
        for (itemStack in InventoryUtils.getArmor()) {
            val internalName = itemStack?.getInternalNameOrNull() ?: continue
            armorItems.addOrPut(internalName, itemStack.count)
        }
        return InventorySnapshot(inventoryItems, armorItems)
    }

    @HandleEvent
    fun onWorldChange() {
        inventorySnapshot = InventorySnapshot()
    }

    internal data class InventorySnapshot(
        val inventoryItems: Map<NeuInternalName, Int> = emptyMap(),
        val armorItems: Map<NeuInternalName, Int> = emptyMap(),
    ) {
        fun isEmpty(): Boolean = inventoryItems.isEmpty() && armorItems.isEmpty()
    }

    internal fun calculateAddedItems(
        oldSnapshot: InventorySnapshot,
        newSnapshot: InventorySnapshot,
    ): Map<NeuInternalName, Int> = buildMap {
        for ([internalName, newInventoryAmount] in newSnapshot.inventoryItems) {
            val oldInventoryAmount = oldSnapshot.inventoryItems[internalName] ?: 0
            val inventoryDiff = newInventoryAmount - oldInventoryAmount
            if (inventoryDiff <= 0) continue

            val oldArmorAmount = oldSnapshot.armorItems[internalName] ?: 0
            val newArmorAmount = newSnapshot.armorItems[internalName] ?: 0
            val armorRemoved = (oldArmorAmount - newArmorAmount).coerceAtLeast(0)
            val addedAmount = inventoryDiff - armorRemoved
            if (addedAmount > 0) {
                this[internalName] = addedAmount
            }
        }
    }

    @HandleEvent
    private fun onInventoryClose() {
        val item = MinecraftCompat.localPlayerOrNull?.getItemOnCursor() ?: return
        val internalNameOrNull = item.getInternalNameOrNull() ?: return
        ignoreItem(500.milliseconds, internalNameOrNull)
    }

    @HandleEvent
    fun onSlotClick(event: GuiContainerEvent.SlotClickEvent) {
        ignoreItem(500.milliseconds) { true }

        val itemName = event.item?.hoverName.formattedTextCompatLeadingWhiteLessResets()
        checkAHMovements(itemName)
    }

    private fun checkAHMovements(itemName: String) {
        val inventoryName = InventoryUtils.openInventoryName()

        // cancel own auction
        if (inventoryName.let { it == "BIN Auction View" || it == "Auction View" }) {
            if (itemName == "§cCancel Auction") {
                val item = InventoryUtils.getItemAtSlotIndex(13)
                val internalName = item?.getInternalNameOrNull() ?: return
                ignoreItem(5.seconds, internalName)
            }
        }

        // bought item from bin ah
        if (inventoryName == "Confirm Purchase" && itemName == "§aConfirm") {
            val item = InventoryUtils.getItemAtSlotIndex(13)
            val internalName = item?.getInternalNameOrNull() ?: return
            ignoreItem(5.seconds, internalName)
        }

        // bought item from normal ah
        if (inventoryName == "Auction View" && itemName == "§6Collect Auction") {
            val item = InventoryUtils.getItemAtSlotIndex(13)
            val internalName = item?.getInternalNameOrNull() ?: return
            ignoreItem(5.seconds, internalName)
        }

        // collected all items in "own bins"
        if (inventoryName == "Your Bids" && itemName == "§aClaim All") {
            for (stack in InventoryUtils.getItemsInOpenChest().map { it.item }) {
                if (stack.getLore().any { it == "§7Status: §aSold!" || it == "7Status: §aEnded!" }) {
                    val internalName = stack.getInternalNameOrNull() ?: return
                    ignoreItem(5.seconds, internalName)
                }
            }
        }

        // items in anvil
        if (inventoryName == "Anvil") {
            for (stack in InventoryUtils.getItemsAtSlots(13, 29, 33)) {
                val internalName = stack.getInternalNameOrNull() ?: continue
                ignoreItem(5.seconds, internalName)
            }
        }
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        sackToInventoryChatPattern.matchMatcher(event.message) {
            val name = group("name")
            ignoreItem(500.milliseconds) { it.repoItemName.contains(name) }
        }
    }

    fun ignoreItem(duration: Duration, internalName: NeuInternalName) {
        ignoreItem(duration) { it == internalName }
    }

    fun ignoreItem(duration: Duration, condition: (NeuInternalName) -> Boolean) {
        ignoredItemsUntil.add(IgnoredItem(condition, SimpleTimeMark.now() + duration))
    }

    private val ignoredItemsUntil = mutableListOf<IgnoredItem>()

    class IgnoredItem(val condition: (NeuInternalName) -> Boolean, val blockedUntil: SimpleTimeMark)

    private fun addItem(internalName: NeuInternalName, add: Int) {
        if (SkyBlockUtils.lastWorldSwitch.passedSince() < 3.seconds) return

        ignoredItemsUntil.removeIf { it.blockedUntil.isInPast() }
        if (ignoredItemsUntil.any { it.condition(internalName) }) {
            return
        }

        if (internalName.startsWith("MAP-")) return

        ItemAddInInventoryEvent(internalName, add).post()
    }
}
