package at.hannibal2.skyhanni.events.minecraft

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

class ScoreboardTitleUpdateEvent(val title: String, objectiveName: String) : SkyHanniEvent() {
    // The objective name is different depending on what gamemode you are playing in hypixel, or in what lobby.
    // In SkyWars its 'skyLobby' in the main lobby its 'MainScoreboard', in BedWars and prototype lobby its 'Prototype', and so on.
    // When in SkyBlock, it is called 'SBScoreboard'.
    val isSkyblock: Boolean = objectiveName == "SBScoreboard"
}

/** Fired on the main thread after the client applied an experience packet from the server. */
@PrimaryFunction("onExperienceUpdate")
object ExperienceUpdateEvent : SkyHanniEvent()
