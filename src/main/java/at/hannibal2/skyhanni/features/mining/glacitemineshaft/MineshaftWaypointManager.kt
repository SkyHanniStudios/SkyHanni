package at.hannibal2.skyhanni.features.mining.glacitemineshaft

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.PartyApi
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.KeyPressEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.events.mining.CorpseFoundEvent
import at.hannibal2.skyhanni.events.mining.CorpseLootedEvent
import at.hannibal2.skyhanni.features.mining.glacitemineshaft.corpse.CorpseType
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.isInLoadedChunk
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.HypixelCommands
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object MineshaftWaypointManager {
    private val config get() = SkyHanniMod.feature.mining.glaciteMineshaft.waypointsConfig

    private const val LADDER_BLOCKS_FORWARD = 7
    private const val LADDER_BLOCKS_RIGHT = 2
    private const val LADDER_BLOCKS_DOWN = 15

    /**
     * REGEX-TEST: Exit the Glacite Mineshaft
     */
    private val exitArmorStandPattern by RepoPattern.pattern(
        "mining.glacitemineshaft.exitarmorstand",
        "Exit the Glacite Mineshaft",
    )

    val waypoints = mutableListOf<MineshaftWaypoint>()
    private var ladderLocation: LorenzVec? = null
    private var timeLastShared = SimpleTimeMark.farPast()

    @HandleEvent
    private fun onWorldChange() {
        waypoints.clear()
        ladderLocation = null
    }

    // This isn't limited to Mineshafts because the armor stand could be sent before the island is detected.
    @HandleEvent
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        if (!exitArmorStandPattern.matches(event.cleanName)) return
        if (hasWaypoint(MineshaftWaypoint.Type.ENTRANCE)) return

        val location = event.entity.getLorenzVec().roundToBlock()
        waypoints.add(MineshaftWaypoint(type = MineshaftWaypoint.Type.ENTRANCE, location = location))
    }

    // Not limited to Mineshaft because the player could move before the island is detected.
    @HandleEvent
    private fun onTick() {
        val location = ladderLocation ?: calculateLadderLocation() ?: return
        ladderLocation = location

        if (IslandType.MINESHAFT.isInIsland() && !hasWaypoint(MineshaftWaypoint.Type.LADDER)) {
            waypoints.add(MineshaftWaypoint(type = MineshaftWaypoint.Type.LADDER, location = location))
        }
    }

    @HandleEvent
    private fun onCorpseFound(event: CorpseFoundEvent) {
        waypoints.add(MineshaftWaypoint(MineshaftWaypoint.Type.FOUND_CORPSE, event.location, event.corpseType))

        // Only display a message when Found Corpse waypoints are enabled.
        if (config.types.foundCorpse) {
            val article = if (event.corpseType == CorpseType.UMBER) "an" else "a"
            ChatUtils.chat("Found $article ${event.corpseType} Corpse§e at ${event.location.toLocalFormat()}.")
        }
    }

    @HandleEvent
    private fun onCorpseLooted(event: CorpseLootedEvent) {
        val closestWaypoint = waypoints.filter { it.isCorpse && it.location.distanceToPlayer() <= 5 }
            .minByOrNull { it.location.distanceToPlayer() } ?: return

        closestWaypoint.type = MineshaftWaypoint.Type.LOOTED_CORPSE
    }

    @HandleEvent
    private fun onKeyPress(event: KeyPressEvent) {
        if (MinecraftCompat.screen != null) return
        if (event.key != config.shareCorpseKeybind) return
        if (timeLastShared.passedSince() < 500.milliseconds) return

        val closestWaypoint = waypoints.filter { it.location.distanceToPlayer() <= 5 }
            .minByOrNull { it.location.distanceToPlayer() } ?: return

        timeLastShared = SimpleTimeMark.now()
        val location = closestWaypoint.location.toChatFormat()
        val type = closestWaypoint.label
        val message = "$location | ($type)"

        if (PartyApi.partyMembers.isNotEmpty()) {
            HypixelCommands.partyChat(message)
        } else {
            HypixelCommands.allChat(message)
        }
    }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        waypoints
            .filter { it.shouldRender }
            .forEach {
                event.drawWaypointFilled(it.location, it.fillColor.toColor(), seeThroughBlocks = true)
                event.drawDynamicText(it.location, it.textDisplay, it.labelScale)
            }
    }

    private fun hasWaypoint(type: MineshaftWaypoint.Type) = waypoints.any { it.type == type }

    private fun calculateLadderLocation(): LorenzVec? {
        // Prevents using old location before the chunk is loaded.
        val spawnLocation = LocationUtils.getBlockBelowPlayer()
        if (!spawnLocation.isInLoadedChunk()) return null

        val forward = LocationUtils.calculatePlayerFacingDirection()
        val right = forward.rotateXZ(Math.toRadians(270.0))
        val offset = forward * LADDER_BLOCKS_FORWARD + right * LADDER_BLOCKS_RIGHT
        return (spawnLocation + offset).down(LADDER_BLOCKS_DOWN)
    }
}
