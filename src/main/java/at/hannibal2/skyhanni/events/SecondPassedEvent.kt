package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.PollingEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

@PrimaryFunction("onSecondPassed")
class SecondPassedEvent(private val totalSeconds: Int) : PollingEvent() {
    fun repeatSeconds(i: Int) = totalSeconds % i == 0
}
