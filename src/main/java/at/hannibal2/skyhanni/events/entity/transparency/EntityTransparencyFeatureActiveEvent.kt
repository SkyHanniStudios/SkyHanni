package at.hannibal2.skyhanni.events.entity.transparency

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/** Fires once per second. [EntityTransparencyTickEvent] only fires while a listener has called [setActive]. */
@PrimaryFunction("onEntityTransparencyFeatureActive")
class EntityTransparencyFeatureActiveEvent : SkyHanniEvent() {
    var isActive = false
        private set

    fun setActive(status: Boolean = true) {
        if (status) isActive = true
    }
}
