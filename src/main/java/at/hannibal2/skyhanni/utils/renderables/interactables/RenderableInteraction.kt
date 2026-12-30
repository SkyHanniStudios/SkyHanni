package at.hannibal2.skyhanni.utils.renderables.interactables

import at.hannibal2.skyhanni.config.core.config.gui.GuiPositionEditor
import at.hannibal2.skyhanni.data.GuiData
import at.hannibal2.skyhanni.data.RenderData
import at.hannibal2.skyhanni.data.ToolTipData
import at.hannibal2.skyhanni.utils.ConfigUtils
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.renderables.Renderable
import net.minecraft.client.gui.screens.PauseScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.SignEditScreen

object RenderableInteraction {

    private val logger = SkyHanniLogger("debug/renderable")
    private var lastLoggedReasons = emptyList<String>()

    var mousePosition: Pair<Int, Int>? = null
        internal set

    internal var hoverSuppressed = false
        private set

    fun <T> withMousePosition(mousePositionX: Int, mousePositionY: Int, block: () -> T): T {
        val last = mousePosition
        try {
            mousePosition = Pair(mousePositionX, mousePositionY)
            return block()
        } finally {
            mousePosition = last
        }
    }

    internal fun withHoverSuppressed(suppressed: Boolean, block: () -> Unit) {
        val last = hoverSuppressed
        hoverSuppressed = last || suppressed
        try {
            block()
        } finally {
            hoverSuppressed = last
        }
    }

    internal fun shouldAllowLink(bypassChecks: Boolean): Boolean {
        val screen = MinecraftCompat.screen ?: return false

        // Never support grayed out inventories
        if (RenderData.outsideInventory) return false

        if (bypassChecks) return true

        val reasons = findBlockReasons(screen)
        if (reasons.isEmpty()) return true
        logBlocked(reasons)
        return false
    }

    private fun findBlockReasons(screen: Screen): List<String> = buildList {
        if (screen is GuiPositionEditor) add("isGuiPositionEditor")
        if (screen is PauseScreen) add("inMenu")
        if (screen !is SignEditScreen && ToolTipData.lastSlot != null && !GuiData.preDrawEventCancelled) add("isNotInSignAndOnSlot")
        if (ConfigUtils.configScreenCurrentlyOpen) add("isConfigScreen")

        val screenName = screen.javaClass.name
        if (screenName == "gg.skytils.skytilsmod.gui.profile.ProfileGui") add("isInSkytilsPv")
        if (screenName.startsWith("gg.skytils.vigilance.gui.") || screenName.startsWith("gg.skytils.skytilsmod.gui.")) {
            add("isInSkytilsSettings")
        }
    }

    private fun logBlocked(reasons: List<String>) {
        if (reasons == lastLoggedReasons) return
        lastLoggedReasons = reasons
        logger.log("blocked link because: ${reasons.joinToString()}")
    }
}

/**
 * What every renderable that reacts to the mouse shares.
 */
open class InteractionConfig {
    var bypassChecks: Boolean = false
    var condition: () -> Boolean = { true }

    internal fun isActive(renderable: Renderable, mouseOffsetX: Int, mouseOffsetY: Int): Boolean =
        renderable.isHovered(mouseOffsetX, mouseOffsetY) && condition() && RenderableInteraction.shouldAllowLink(bypassChecks)
}
