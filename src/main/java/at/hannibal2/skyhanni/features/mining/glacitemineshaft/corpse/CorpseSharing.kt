package at.hannibal2.skyhanni.features.mining.glacitemineshaft.corpse

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.PartyApi
import at.hannibal2.skyhanni.data.hypixel.chat.event.PartyChatEvent
import at.hannibal2.skyhanni.data.hypixel.chat.event.PlayerAllChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.mining.CorpseFoundEvent
import at.hannibal2.skyhanni.features.mining.glacitemineshaft.MineshaftWaypointManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RegexUtils.toLorenzVec
import at.hannibal2.skyhanni.utils.ThrottledRun
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.player.LocalPlayer
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CorpseSharing {

    /**
     * REGEX-TEST: x: -164, y: 8, z: -154 | (Lapis Corpse)
     * REGEX-TEST: x: 141, y: 14, z: -131
     * REGEX-TEST: x: -9, y: 135, z: 20 | (Tungsten Corpse)
     */
    private val mineshaftCoordsPattern by RepoPattern.pattern(
        "mineshaft.corpse.coords",
        "x: (?<x>-?\\d+), y: (?<y>-?\\d+), z: (?<z>-?\\d+)(?:.+)?",
    )

    private val config get() = SkyHanniMod.feature.mining.glaciteMineshaft.waypointsConfig

    // This list keeps track of already shared waypoints by anyone in the chat.
    // They aren't rendered and are only intended to prevent a waypoint from being shared multiple times.
    private val sharedWaypoints = mutableListOf<LorenzVec>()

    private val corpseSharer = ThrottledRun(1.seconds, ::shareCorpse)

    @HandleEvent
    private fun onConfigLoad() = config.autoShareCorpses.onEnable(corpseSharer::request)

    @HandleEvent(onlyOnIsland = IslandType.MINESHAFT)
    private fun onPlayerMove(event: EntityMoveEvent<LocalPlayer>) = corpseSharer.request()

    @HandleEvent(onlyOnIsland = IslandType.MINESHAFT, priority = HandleEvent.LOW)
    private fun onCorpseFound(event: CorpseFoundEvent) = corpseSharer.request()

    @HandleEvent(onlyOnIsland = IslandType.MINESHAFT, priority = HandleEvent.LOW)
    private fun onChat() = corpseSharer.request()

    @HandleEvent(onlyOnIsland = IslandType.MINESHAFT)
    private fun onPartyChat(event: PartyChatEvent.Allow) {
        handleChatEvent(event.author, event.message)
    }

    @HandleEvent(onlyOnIsland = IslandType.MINESHAFT)
    private fun onAllChat(event: PlayerAllChatEvent.Allow) {
        handleChatEvent(event.author, event.message)
    }

    @HandleEvent
    private fun onWorldChange() {
        sharedWaypoints.clear()
    }

    private fun handleChatEvent(author: String, message: String) {
        if (PlayerUtils.getName() in author) return

        mineshaftCoordsPattern.matchMatcher(message) {
            val location = toLorenzVec() ?: return

            // Return if someone had already sent a location nearby
            if (sharedWaypoints.any { it.distance(location) <= 5 }) return
            sharedWaypoints.add(location)
        }
    }

    private fun shareCorpse() {
        if (!IslandType.MINESHAFT.isInIsland() || !config.autoShareCorpses.get() || PartyApi.partyMembers.isEmpty()) return
        val closestCorpse = MineshaftWaypointManager.waypoints.filter { it.isCorpse && !it.isShared }
            .filterNot { corpse ->
                sharedWaypoints.any { corpse.location.distance(it) <= 5 }
            }
            .filter { it.location.distanceToPlayer() <= 5 }
            .minByOrNull { it.location.distanceToPlayer() } ?: return

        val location = closestCorpse.location.toChatFormat()
        val type = closestCorpse.label

        HypixelCommands.partyChat("$location | ($type)")
        closestCorpse.isShared = true
        corpseSharer.request()
    }
}
