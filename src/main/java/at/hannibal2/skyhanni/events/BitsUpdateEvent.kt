package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

sealed class BitsUpdateEvent(val bits: Int, val bitsAvailable: Int, val difference: Int) : SkyHanniEvent() {
    class BitsGain(bits: Int, bitsAvailable: Int, difference: Int) : BitsUpdateEvent(bits, bitsAvailable, difference)
    class BitsSpent(bits: Int, bitsAvailable: Int, difference: Int) : BitsUpdateEvent(bits, bitsAvailable, difference)
}

class BitsAvailableUpdateEvent(val bitsAvailable: Int) : SkyHanniEvent()

/** Fired on the main thread after the stored booster cookie expiry was updated. */
@PrimaryFunction("onBoosterCookieUpdate")
object BoosterCookieUpdateEvent : SkyHanniEvent()
