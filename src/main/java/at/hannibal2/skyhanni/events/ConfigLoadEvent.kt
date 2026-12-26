package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when SkyHanni's config is loaded or reloaded.
 *
 * Fired on the main thread from `CofigManager`.
 * Use [StorageLoadEvent] if you want to listen for other config file loads instead.
 * This may be fired in the preinit phase, before the game is fully initialized, so be careful when accessing game state.
 *
 * This event may fires multiple times per session
 */
@PrimaryFunction("onConfigLoad")
object ConfigLoadEvent : SkyHanniEvent()
