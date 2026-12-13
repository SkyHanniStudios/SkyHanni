package at.hannibal2.skyhanni.test.worldrender

import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNode
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.draw3DBezier2
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.draw3DPathWithWaypoint
import java.awt.Color

@SkyHanniModule(devOnly = true)
object BezierPathWorldRenderTest : WorldRenderTest("bezier_path") {
    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val start = position.origin
        event.draw3DBezier2(
            p1 = start,
            control = start.add(x = 2.0, y = 2.0),
            p3 = start.add(x = 4.0),
            color = Color.CYAN,
            lineWidth = 3,
            depth = true,
        )
    }
}

@SkyHanniModule(devOnly = true)
object PathWithWaypointsWorldRenderTest : WorldRenderTest("path_with_waypoints") {
    private val path by lazy {
        Graph(
            listOf(
                GraphNode(1, LorenzVec(0.0, 0.0, 0.0), "§aStart"),
                GraphNode(2, LorenzVec(2.0, 0.0, 1.0), "§eMiddle"),
                GraphNode(3, LorenzVec(4.0, 0.0, 0.0), "§cFinish"),
            ),
        )
    }

    override fun render(event: SkyHanniRenderWorldEvent, position: WorldRenderTestPosition) {
        val positionedPath = Graph(
            path.map { node ->
                GraphNode(
                    node.id,
                    position.origin + node.position,
                    node.name,
                )
            },
        )
        event.draw3DPathWithWaypoint(
            path = positionedPath,
            colorLine = Color.YELLOW,
            lineWidth = 3,
            depth = true,
            startAtEye = false,
            showNodeNames = true,
            markLastBlock = true,
        )
    }
}
