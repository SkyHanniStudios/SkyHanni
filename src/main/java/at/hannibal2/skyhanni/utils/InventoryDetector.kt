package at.hannibal2.skyhanni.utils

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.InventoryCloseEvent
import at.hannibal2.skyhanni.events.InventoryFullyOpenedEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import java.util.concurrent.CopyOnWriteArrayList
import java.util.regex.Pattern

/**
 * The InventoryDetector tracks whether an inventory is open and provides
 * an inventory open consumer and a isInside function to handle inventory check logic.
 *
 * @property onOpenInventory A callback triggered when the given inventory is detected to be open. Optional.
 * @property onCloseInventory A callback triggered when the inventory is closed. Optional.
 * @property checkInventoryName Define what inventory name or names we are looking for.
 */
class InventoryDetector(
    val checkInventoryName: (String) -> Boolean,
    val onOpenInventory: (InventoryFullyOpenedEvent) -> Unit = {},
    val onCloseInventory: (InventoryCloseEvent) -> Unit = {},
) {

    constructor(
        onOpenInventory: (InventoryFullyOpenedEvent) -> Unit = {},
        onCloseInventory: (InventoryCloseEvent) -> Unit = {},
        repoPattern: () -> Pattern,
    ) : this(
        checkInventoryName = { name -> repoPattern().matches(name) },
        onOpenInventory = onOpenInventory,
        onCloseInventory = onCloseInventory,
    )

    init {
        detectors.add(this)
    }

    private var inInventory = false

    /**
     * Check if the player is currently inside this inventory.
     */
    fun isInside() = inInventory

    @SkyHanniModule
    companion object {
        private val detectors = CopyOnWriteArrayList<InventoryDetector>()

        @HandleEvent(priority = HandleEvent.HIGHEST)
        private fun onInventoryClose(event: InventoryCloseEvent) {
            detectors.forEach {
                it.inInventory = false
                it.onCloseInventory(event)
            }
        }

        @HandleEvent(priority = HandleEvent.HIGHEST)
        private fun onInventoryFullyOpened(event: InventoryFullyOpenedEvent) {
            detectors.forEach { it.updateInventoryState(event) }
        }
    }

    fun forceUpdate(event: InventoryFullyOpenedEvent) {
        updateInventoryState(event)
    }

    private fun updateInventoryState(event: InventoryFullyOpenedEvent) {
        inInventory = try {
            checkInventoryName(event.inventoryName)
        } catch (e: Exception) {
            ErrorManager.logErrorWithData(e, "Failed checking inventory state")
            false
        }

        if (inInventory) {
            try {
                onOpenInventory(event)
            } catch (e: Exception) {
                ErrorManager.logErrorWithData(e, "Failed to run inventory open in InventoryDetector")
            }
        }
    }
}
