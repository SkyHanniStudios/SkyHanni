package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when SkyHanni's config is loaded or reloaded.
 *
 * Fired on the main thread from `CofigManager`.
 *
 * This event may fires multiple times per session
 */
@PrimaryFunction("onConfigLoad")
object ConfigLoadEvent : SkyHanniEvent()
