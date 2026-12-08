package at.hannibal2.skyhanni.events.dungeon

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

@PrimaryFunction("onDungeonEnter")
class DungeonEnterEvent(val dungeonFloor: String) : SkyHanniEvent()
