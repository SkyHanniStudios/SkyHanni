package at.hannibal2.skyhanni.events.garden.visitor

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.features.garden.visitor.VisitorApi
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * Fired when a garden visitor is gone from the tab list, at the latest 10 seconds after its offer was refused.
 *
 * The visitor is already removed from [VisitorApi] at this point, but its entity can still be loaded.
 *
 * @param visitor The visitor that left.
 */
@PrimaryFunction("onVisitorLeft")
class VisitorLeftEvent(val visitor: VisitorApi.Visitor) : SkyHanniEvent()
