package at.hannibal2.skyhanni.events.bingo

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

@PrimaryFunction("onBingoCardUpdate")
object BingoCardUpdateEvent : SkyHanniEvent()

/** Fired when the player switches to or away from a bingo profile. */
@PrimaryFunction("onBingoProfileChange")
object BingoProfileChangeEvent : SkyHanniEvent()
