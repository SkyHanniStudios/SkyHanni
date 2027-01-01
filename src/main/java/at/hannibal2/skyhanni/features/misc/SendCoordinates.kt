package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawColor
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.player.LocalPlayer
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object SendCoordinates {

    private val config get() = SkyHanniMod.feature.misc.patcherCoordsWaypoint
    private val waypoints = mutableListOf<SharedWaypoint>()
    private val logger = SkyHanniLogger("misc/send_coords")

    /**
     * REGEX-TEST: hannibal2: x: 2, y: 3, z: 4
     * REGEX-TEST: hannibal2: x: 2, y: 3, z: 4broken
     * REGEX-TEST: hannibal2: x: 2, y: 3, z: 4 extra text
     */
    private val coordinatePattern by RepoPattern.pattern(
        "misc.patchercoords.coords",
        "(?<playerName>.*): [xX]: (?<x>[0-9.-]+),? [yY]: (?<y>[0-9.-]+),? [zZ]: (?<z>[0-9.-]+(?: .*)?)",
    )

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!config.enabled) return

        val message = event.cleanMessage
        coordinatePattern.matchMatcher(message) {
            var description = group("playerName").split(" ").last()
            val x = group("x").toFloat()
            val y = group("y").toFloat()

            val end = group("z")
            val z = if (end.contains(" ")) {
                val split = end.split(" ")
                val extra = split.drop(1).joinToString(" ").take(50)
                description += " $extra"

                split.first().toFloat()
            } else end.toFloat()
            waypoints.add(SharedWaypoint(LorenzVec(x, y, z), description, SimpleTimeMark.now()))
            DelayedRun.runDelayed(5.seconds, ::removeOldWaypoints)
            DelayedRun.runDelayed(config.duration.seconds, ::removeOldWaypoints)
            logger.log("got waypoint coords and username")
        }
    }

    @HandleEvent(priority = HandleEvent.HIGH)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!config.enabled) return

        for (beacon in waypoints) {
            val location = beacon.location
            val distance = location.distanceToPlayer()
            val formattedDistance = distance.toInt().addSeparators()

            // TODO add chroma color support via config
            event.drawColor(location, LorenzColor.DARK_GREEN.toChromaColor(), alpha = 1f)
            event.drawWaypointFilled(location, config.color.toColor(), seeThroughBlocks = true, beacon = true)
            event.drawString(location.blockCenter(), beacon.name + " §e[${formattedDistance}m]", true, LorenzColor.DARK_BLUE.toColor())
        }
    }

    @HandleEvent
    private fun onEntityMove(event: EntityMoveEvent<LocalPlayer>) {
        removeOldWaypoints()
    }

    private fun removeOldWaypoints() {
        val location = LocationUtils.playerLocation()
        // removed beacon!
        waypoints.removeIf { it.time.passedSince() >= 5.seconds && location.distanceIgnoreY(it.location) < 5 }

        // removed beacon after time!
        waypoints.removeIf { it.time.passedSince() >= config.duration.seconds }
    }

    @HandleEvent
    fun onWorldChange() {
        waypoints.clear()
        logger.log("Reset everything (world change)")
    }

    data class SharedWaypoint(val location: LorenzVec, val name: String, val time: SimpleTimeMark)

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(39, "misc.patcherSendCoordWaypoint", "misc.patcherCoordsWaypoint.enabled")
    }
}
