package at.hannibal2.skyhanni.features.inventory

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.HandleEvent.Companion.HIGHEST
import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.GuiKeyPressEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.KeyboardManager.isActive
import at.hannibal2.skyhanni.utils.KeyboardManager.isKeyHeld
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object InventoryCloseWithNonMousePreventer {
    private val patternGroup = RepoPattern.group("inventory")
    private val closeButtonPatterns by patternGroup.list(
        "inventory.closebuttons",
        "Close",
    )
    private val config get() = SkyHanniMod.feature.inventory.closePrevention

    @HandleEvent(priority = HIGHEST)
    private fun onGuiKeyboardKeyPress(event: GuiKeyPressEvent.GuiKeyboardKeyPressEvent) {
        if (!config.enabled) return
        if (KeyboardManager.isShiftKeyDown()) return
        if (inventoryButtonDown() || escapeKeyHeld()) return
        val underMouseItemStack = event.stackUnderCursor ?: return
        ChatUtils.debug(underMouseItemStack.hoverName.string.removeColor())
        if (closeButtonPatterns.matches(underMouseItemStack.hoverName.string.removeColor())) {
            event.sendPreventClosureTitle()
        }
    }

    private fun SkyHanniEvent.Cancellable.sendPreventClosureTitle() {
        TitleManager.sendTitle(
            "§cInventory Close Preventer Prevented Close",
            subtitleText = "§7Hold §eShift §7to bypass",
            duration = 5.seconds,
            location = TitleManager.TitleLocation.INVENTORY,
        )
        SoundUtils.playErrorSound()
        cancel()
    }

    fun escapeKeyHeld(): Boolean = config.shouldIgnoreEscapeKey && GLFW.GLFW_KEY_ESCAPE.isKeyHeld()

    fun inventoryButtonDown(): Boolean = config.shouldIgnoreInventoryKey && Minecraft.getInstance().options.keyInventory.isActive()
}
