package at.hannibal2.skyhanni.events

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

@PrimaryFunction("onIslandGraphReload")
class IslandGraphReloadEvent(val graph: Graph) : SkyHanniEvent()

/** Fired after the island graph node closest to the player changed, also in lobbies with a loaded graph. */
@PrimaryFunction("onClosestGraphNodeChange")
object ClosestGraphNodeChangeEvent : SkyHanniEvent()
