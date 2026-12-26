package at.hannibal2.skyhanni.utils.compat

import at.hannibal2.skyhanni.compat.ReiCompat
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.SafeItemStack
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.Slot
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

//? if >= 26.4 {
import net.minecraft.client.gui.components.inventory.SlotGroup
import net.minecraft.client.gui.components.inventory.SlotWidget
//?}

fun LocalPlayer.getItemOnCursor(): SafeItemStack? {
    val stack = this.containerMenu.carried
    if (stack.isEmpty) return null
    return stack
}

val ContainerScreen.container: AbstractContainerMenu
    get() = this.menu

object InventoryCompat {

    internal var scriptedClick = false
        private set

    /**
     * Use [at.hannibal2.skyhanni.events.GuiKeyPressEvent.stackUnderCursor] instead when handling a
     * [at.hannibal2.skyhanni.events.GuiKeyPressEvent].
     */
    fun stackUnderCursor(): SafeItemStack? {
        val screen = MinecraftCompat.screen as? SkyHanniGuiContainer ?: return null
        val stack = screen.slotUnderCursor()?.item
        if (stack != null) return stack
        return ReiCompat.getHoveredStackFromRei()
    }

    fun slotUnderCursor(): Slot? {
        val screen = MinecraftCompat.screen as? SkyHanniGuiContainer ?: return null
        return screen.slotUnderCursor()
    }

    fun SkyHanniGuiContainer.slotUnderCursor(): Slot? {
        //? if >= 26.4 {
        // Supports Keyboard navigation
        return this.children().flatMap {
            when (it) {
                is SlotWidget -> listOf(it)
                is SlotGroup -> it.children()
                else -> emptyList()
            }
        }.find { it.isHighlighted }?.slot()
        //?} else
        //return this.hoveredSlot
    }

    /**
     * Internal method, not meant to be called directly. Prefer [InventoryUtils.clickSlot].
     */
    internal fun clickInventorySlot(windowId: Int, slotId: Int, mouseButton: Int, mode: ContainerInput) {
        val controller = Minecraft.getInstance().gameMode ?: return
        val player = MinecraftCompat.localPlayerOrNull ?: return
        controller.handleContainerInput(windowId, slotId, mouseButton, mode, player)
    }

    /**
     * Internal method, not meant to be called directly. Prefer [InventoryUtils.mouseClickSlot].
     */
    internal fun mouseClickInventorySlot(slot: Int, mouseButton: Int, mode: ContainerInput) {
        if (slot < 0) return
        val gui = MinecraftCompat.screen
        if (gui is AbstractContainerScreen<*>) try {
            scriptedClick = true
            //~ if < 26.4 'null' -> 'gui.menu.getSlot(slot)'
            gui.slotClicked(null, slot, mouseButton, mode)
        } finally {
            scriptedClick = false
        }
    }

    fun containerSlots(container: SkyHanniGuiContainer): List<Slot> =
        container.menu.slots

    fun getWindowIdOrNull(): Int? =
        (MinecraftCompat.screen as? MenuAccess<*>)?.menu?.containerId

    fun getWindowId(): Int =
        getWindowIdOrNull() ?: ErrorManager.skyHanniError("windowId is null")

    fun Array<SafeItemStack?>?.filterNotNullOrEmpty(): List<SafeItemStack>? {
        return this?.filterNotNull()?.filter { it.isNotEmpty() }
    }

    fun Array<SafeItemStack?>?.convertEmptyToNull(): Array<SafeItemStack?>? {
        if (this == null) return null
        if (this.isEmpty()) return this
        val new: MutableList<SafeItemStack?> = mutableListOf()
        for (stack in this) {
            if (!stack.isNotEmpty()) new.add(null)
            else new.add(stack)
        }
        return new.normalizeAsArray()
    }

    @OptIn(ExperimentalContracts::class)
    fun SafeItemStack?.isNotEmpty(): Boolean {
        contract {
            returns(true) implies (this@isNotEmpty != null)
        }
        this ?: return false
        return !this.isEmpty
    }

    fun SafeItemStack?.orNull(): SafeItemStack? {
        return this?.takeUnless { it.isEmpty }
    }
}
