package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.events.GuiContainerEvent.DrawSlotEvent
import at.hannibal2.skyhanni.events.GuiContainerEvent.SlotClickEvent
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.InventoryCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.compat.SkyHanniGuiContainer
import com.llamalad7.mixinextras.injector.wrapoperation.Operation
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.components.inventory.SlotWidget
import net.minecraft.network.chat.Component
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.Slot

object SlotWidgetHook {
    private var tooltipGraphics: GuiGraphicsExtractor? = null

    private val gui get() = MinecraftCompat.screen as? SkyHanniGuiContainer

    @JvmStatic
    fun onDrawSlot(graphics: GuiGraphicsExtractor, slot: Slot, x: Int, y: Int): Boolean {
        if (!slot.isActive) return false
        val gui = gui ?: return false
        return graphics.translated(x - slot.x, y - slot.y) {
            DrawSlotEvent.GuiContainerDrawSlotPre(gui, gui.menu, slot).post().isCancelled
        }
    }

    @JvmStatic
    fun onDrawSlotPost(graphics: GuiGraphicsExtractor, slot: Slot, x: Int, y: Int) {
        if (!slot.isActive) return
        val gui = gui ?: return
        graphics.translated(x - slot.x, y - slot.y) {
            DrawSlotEvent.GuiContainerDrawSlotPost(gui, gui.menu, slot).post()
        }
    }

    @JvmStatic
    fun withContainerOffset(graphics: GuiGraphicsExtractor, leftPos: Int, topPos: Int, action: Runnable) =
        graphics.translated(leftPos, topPos, action::run)

    @JvmStatic
    fun withTooltipGraphics(graphics: GuiGraphicsExtractor, action: Runnable) {
        tooltipGraphics = graphics
        try {
            action.run()
        } finally {
            tooltipGraphics = null
        }
    }

    @JvmStatic
    fun createTooltip(lines: MutableList<Component>, stack: SafeItemStack, original: Operation<Tooltip?>): Tooltip? {
        val graphics = tooltipGraphics ?: return original.call(lines, stack)
        val processed = ToolTipData.processModernTooltip(graphics, stack, lines)
        return if (processed.isEmpty()) null else original.call(processed, stack)
    }

    @JvmStatic
    fun onMouseClick(
        screen: Any,
        @Suppress("ForbiddenVoid")
        original: Operation<Void>,
        widget: SlotWidget?,
        slotId: Int,
        containerButton: Int,
        containerInput: ContainerInput,
    ) {
        val gui = screen as SkyHanniGuiContainer
        val target = widget ?: if (InventoryCompat.scriptedClick) gui.widgetFor(slotId) else null
        val event = SlotClickEvent.postEvent(gui, gui.menu, slotId, containerButton, containerInput)

        if (event == null) {
            original.call(target, slotId, containerButton, containerInput)
            return
        }

        if (event.isCancelled) return

        original.call(
            if (event.slotId == slotId) target else gui.widgetFor(event.slotId),
            event.slotId,
            event.rawButton(),
            event.clickType,
        )
    }

    private fun SkyHanniGuiContainer.widgetFor(slotId: Int): SlotWidget? = slotGroups.firstNotNullOfOrNull { group ->
        group.children().firstOrNull { it.slot().index == slotId }
    }

    private inline fun <T> GuiGraphicsExtractor.translated(x: Int, y: Int, action: () -> T): T {
        pose().pushMatrix()
        pose().translate(x.toFloat(), y.toFloat())
        try {
            return action()
        } finally {
            pose().popMatrix()
        }
    }
}
