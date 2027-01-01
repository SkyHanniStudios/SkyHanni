package at.hannibal2.skyhanni.events.render.gui

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.client.gui.screens.Screen

/** Fired while the screen changes from [previousGui] to [gui]. Can fire more than once per change. */
class GuiScreenOpenEvent(val gui: Screen?) : SkyHanniEvent() {
    val previousGui: Screen? = MinecraftCompat.screen
}
