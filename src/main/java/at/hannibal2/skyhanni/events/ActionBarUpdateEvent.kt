package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import net.minecraft.network.chat.Component

/**
 * Fired for every action bar message the server sends as system chat, also outside SkyBlock and when the text did not change.
 * Not fired for messages created by SkyHanni, nor for `ClientboundSetActionBarTextPacket`.
 *
 * @param actionBar The received text with color codes.
 * @param chatComponent The component that is shown. Replace it, or pass a string with color codes to [changeActionBar].
 */
@PrimaryFunction("onActionBarUpdate")
class ActionBarUpdateEvent(
    @Deprecated("Use cleanActionBar unless you really need color codes", ReplaceWith("this.cleanActionBar"))
    val actionBar: String,
    var chatComponent: Component,
) : SkyHanniEvent() {
    /** Plain text of the received component without color codes, not affected by [changeActionBar] or `/shtestactionbar`. */
    val cleanActionBar: String = chatComponent.string.removeColor()

    fun changeActionBar(newText: String) {
        chatComponent = newText.asComponent()
    }
}
