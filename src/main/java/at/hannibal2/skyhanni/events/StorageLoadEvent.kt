package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.config.ConfigFileType
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when a config file is loaded from disk, after the config manager has updated its internal state.
 * This DOES NOT fire for feature config files, which are handled by [ConfigLoadEvent].
 * This is usually fired in the preinit phase, before the game is fully initialized, so be careful when accessing game state.
 */
@PrimaryFunction("onStorageLoad")
class StorageLoadEvent(val type: ConfigFileType) : SkyHanniEvent()
