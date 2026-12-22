package at.hannibal2.skyhanni.events.menu

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.menu.MenuChangeRecord
import at.hannibal2.skyhanni.data.menu.MenuItem
import at.hannibal2.skyhanni.data.menu.MenuSnapshot
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired on the main thread when the first full content of a newly opened menu has been read.
 */
@PrimaryFunction("onMenuOpened")
class MenuOpenedEvent(val snapshot: MenuSnapshot<MenuItem>) : SkyHanniEvent()

/**
 * Fired on the main thread once per content or slot packet of the open menu, in packet order, with the snapshot after it.
 */
@PrimaryFunction("onMenuChanged")
class MenuChangedEvent(val record: MenuChangeRecord<MenuItem>, val snapshot: MenuSnapshot<MenuItem>) : SkyHanniEvent()

/**
 * Fired on the main thread when the read menu closes or is replaced, with its last snapshot.
 */
@PrimaryFunction("onMenuClosed")
class MenuClosedEvent(val snapshot: MenuSnapshot<MenuItem>) : SkyHanniEvent()
