package at.hannibal2.skyhanni.test.command

import at.hannibal2.skyhanni.SkyHanniMod.launch
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.OSUtils
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.chat.PaginatedListHelper
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.onClick
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings

/**
 * Chat can not be opened while a menu is open, so menus are recorded first and picked from a list in chat later.
 */
@SkyHanniModule
object CopyInventoryCommand {

    // Shared by the recording message and the list, so that they replace each other
    private val messageId = ChatUtils.getUniqueMessageId()
    private val copyCoroutine = CoroutineSettings("copy inventory to clipboard")

    // Written on the main thread, read by the packet handler
    @Volatile
    private var activeRecordingId: Int? = null
    private var lastRecordingId = 0

    // Never reset, so that an outdated click can not copy a menu from a newer recording
    private var lastEntryId = 0
    private val entries = mutableListOf<RecordedInventory>()

    private fun toggleRecording() {
        if (activeRecordingId == null) startRecording() else stopRecording()
    }

    private fun startRecording() {
        entries.clear()
        activeRecordingId = ++lastRecordingId
        sendRecordingMessage()
    }

    private fun stopRecording() {
        activeRecordingId = null
        showList()
    }

    /**
     * Only the end of the second line changes between updates, so that the text does not jump around.
     */
    private fun sendRecordingMessage() {
        val recordingId = lastRecordingId
        val lastInventory = entries.lastOrNull()?.snapshot?.let {
            " §8| §7Last: §a${it.title} §8(§e${formatItemCount(it.items.size)}§8)"
        }.orEmpty()
        ChatUtils.clickableChat(
            "Recording inventories, click to pick one!\n §7Recorded: §b${entries.size}$lastInventory",
            onClick = { if (activeRecordingId == recordingId) stopRecording() else showList() },
            hover = "§eClick or run /shcopyinventory again to stop recording and show the list!",
            messageId = messageId,
        )
    }

    @HandleEvent
    private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
        val recordingId = activeRecordingId ?: return
        // Resolving internal names needs the screen, which is not open yet when this event fires
        DelayedRun.runNextTickEnd("copy inventory snapshot") {
            if (activeRecordingId == recordingId) event.addEntry()
        }
    }

    private fun InventoryFullyOpenedEvent.addEntry() {
        val snapshot = InventorySnapshot(inventoryName, inventorySize, inventoryItems.toSnapshotItems())
        entries.add(RecordedInventory(++lastEntryId, snapshot))
        sendRecordingMessage()
    }

    private fun Map<Int, SafeItemStack>.toSnapshotItems(): List<SnapshotItem> = toSortedMap().map { [slot, stack] ->
        // The internal name cache works per stack object and can hold a name resolved before the screen was open
        val copy = stack.copy()
        SnapshotItem(slot, copy, copy.getInternalName())
    }

    private fun showList() {
        val ownItemCount = InventoryUtils.getItemsInOwnInventory().size
        val ownInventory = ListEntry("§aOwn Inventory §7(${formatItemCount(ownItemCount)}, current state)") { copyOwnInventory() }
        val recorded = entries.mapIndexed { index, entry ->
            // Click actions are never cleaned up, so they only hold the id and not the items
            val id = entry.id
            val snapshot = entry.snapshot
            ListEntry("§7${index + 1}. §f${snapshot.title} §7(${formatItemCount(snapshot.items.size)})") { copyEntry(id) }
        }

        PaginatedListHelper.display(
            "Copy Inventory §7(newest first)",
            listOf(ownInventory) + recorded.asReversed(),
            chatLineId = messageId,
            emptyMessage = "No inventories recorded.",
        ) { entry ->
            entry.text.asComponent {
                hover = "§eClick to copy to clipboard!".asComponent()
                onClick(oneTime = false) { entry.copyAction() }
            }
        }
    }

    private fun copyEntry(id: Int) {
        val entry = entries.firstOrNull { it.id == id }
        if (entry == null) {
            ChatUtils.userError("This inventory is no longer stored, record it again with /shcopyinventory!")
            return
        }
        copyToClipboard(entry.snapshot)
    }

    private fun copyOwnInventory() {
        val slots = InventoryUtils.getItemsInOwnInventoryWithNull().orEmpty()
        val items = buildMap {
            slots.forEachIndexed { slot, stack ->
                if (stack != null) put(slot, stack)
            }
        }.toSnapshotItems()
        copyToClipboard(InventorySnapshot("Own Inventory", slots.size, items))
    }

    private fun copyToClipboard(snapshot: InventorySnapshot) {
        copyCoroutine.launch {
            val copied = OSUtils.copyToClipboardAsync(snapshot.toText()) ?: false
            if (copied) {
                ChatUtils.chat("Copied ${formatItemCount(snapshot.items.size)} from '${snapshot.title}§e' into the clipboard!")
            } else {
                ChatUtils.userError("Failed to copy '${snapshot.title}§c' into the clipboard!")
            }
        }
    }

    private fun formatItemCount(count: Int): String = StringUtils.pluralize(count, "item", withNumber = true)

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shcopyinventory") {
            description = "Records opened inventories and copies all items of a chosen one to the clipboard"
            category = CommandCategory.DEVELOPER_DEBUG
            simpleCallback { toggleRecording() }
        }
    }

    private class SnapshotItem(val slot: Int, val stack: SafeItemStack, val internalName: NeuInternalName) {
        fun toLines(): List<String> = buildList {
            if (stack.count != 1) add("amount: ${stack.count}")
            addAll(CopyItemCommand.getItemInfo(stack, internalName, skipEmpty = true))
        }
    }

    private class InventorySnapshot(
        val title: String,
        val slotCount: Int,
        val items: List<SnapshotItem>,
    ) {
        fun toText(): String = buildList {
            add("inventory title: '$title'")
            add("inventory size: $slotCount")
            add("items: ${items.size}")
            // Items with the same text share one block
            for ([lines, sameItems] in items.groupBy { it.toLines() }) {
                add("")
                add(formatSlots(sameItems.map { it.slot }))
                addAll(lines)
            }
        }.joinToString("\n")

        private fun formatSlots(slots: List<Int>): String {
            val ranges = mutableListOf<IntRange>()
            for (slot in slots) {
                val previous = ranges.lastOrNull()
                if (previous != null && previous.last + 1 == slot) {
                    ranges[ranges.lastIndex] = previous.first..slot
                } else {
                    ranges.add(slot..slot)
                }
            }
            val label = if (slots.size == 1) "slot" else "slots"
            return "$label: " + ranges.joinToString { if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}" }
        }
    }

    private class RecordedInventory(val id: Int, val snapshot: InventorySnapshot)

    private class ListEntry(val text: String, val copyAction: () -> Unit)
}
