package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.events.HoveredSlotChangeEvent
import at.hannibal2.skyhanni.events.RenderItemTooltipEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipEvent
import at.hannibal2.skyhanni.events.minecraft.ToolTipTextEvent
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.ItemUtils.getLore
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.orNull
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.Slot

// Please use ToolTipTextEvent over ToolTipEvent, ItemHoverEvent, ItemHoverEvent is only used for special use cases (e.g. neu pv)
object ToolTipData {

    init {
        ItemTooltipCallback.EVENT.register { stack, context, type, originalToolTip ->
            val slot = lastSlot
            if (ToolTipTextEvent(slot, stack, originalToolTip).post().isCancelled) {
                originalToolTip.clear()
                return@register
            }
        }
    }

    @JvmStatic
    fun processModernTooltip(
        context: GuiGraphicsExtractor,
        stack: SafeItemStack,
        originalToolTip: MutableList<Component>,
    ): MutableList<Component> {
        val tooltip = originalToolTip.map { it.formattedTextCompatLessResets().removePrefix("§5") }.toMutableList()
        val tooltipCopy = tooltip.toMutableList()
        getTooltip(tooltip)
        RenderItemTooltipEvent(context, stack).post()
        if (tooltip.isEmpty()) {
            return mutableListOf()
        }
        if (tooltip == tooltipCopy) {
            return originalToolTip
        }
        // TODO need a better way to handle this
        val newTooltip = mutableListOf<Component>()
        for ([i, line] in tooltip.withIndex()) {
            if (tooltipCopy.size > i && tooltipCopy[i] == line) {
                newTooltip.add(originalToolTip[i])
            } else {
                newTooltip.add(Component.literal(tooltip[i]))
            }
        }
        return newTooltip
    }

    @JvmStatic
    fun getTooltip(toolTip: MutableList<String>) {
        val slot = lastSlot ?: return
        val itemStack = slot.item.orNull() ?: return
        try {
            @Suppress("DEPRECATION")
            if (ToolTipEvent(slot, itemStack, toolTip).post().isCancelled) {
                toolTip.clear()
            }
        } catch (e: Throwable) {
            ErrorManager.logErrorWithData(
                e, "Error in item tool tip parsing or rendering detected",
                "toolTip" to toolTip,
                "slot" to slot,
                "slotNumber" to slot.index,
                "slotIndex" to slot.containerSlot,
                "itemStack" to itemStack,
                "name" to itemStack.hoverName.formattedTextCompatLeadingWhiteLessResets(),
                "internal name" to itemStack.getInternalName(),
                "lore" to itemStack.getLore(),
            )
        }
    }

    var lastSlot: Slot? = null
        set(value) {
            if (field === value) return
            field = value
            HoveredSlotChangeEvent.post()
        }

}
