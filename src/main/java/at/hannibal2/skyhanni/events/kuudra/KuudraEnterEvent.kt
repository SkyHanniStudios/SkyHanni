package at.hannibal2.skyhanni.events.kuudra

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

@PrimaryFunction("onKuudraEnter")
class KuudraEnterEvent(val kuudraTier: Int) : SkyHanniEvent()
