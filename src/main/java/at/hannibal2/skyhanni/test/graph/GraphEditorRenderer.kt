package at.hannibal2.skyhanni.test.graph

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils
import at.hannibal2.skyhanni.utils.GraphUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.KeyboardManager.fullDisplayName
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.draw3DLine
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawPyramid
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.StringRenderable
import net.minecraft.client.KeyMapping
import java.awt.Color
import kotlin.math.min
import at.hannibal2.skyhanni.utils.KeyboardManager.WasdInputMatrix as Wasd

@SkyHanniModule
object GraphEditorRenderer {

    private val state get() = GraphEditor.state

    private val nodes get() = state.nodes
    private val edges get() = state.edges
    private val closestNode get() = state.closestNode
    private val inNodeMoveMode get() = state.inNodeMoveMode
    private val inTextMode get() = state.inTextMode
    private val inRouteMode get() = state.inRouteMode
    private val activeNode get() = state.activeNode
    private val dissolvePossible get() = state.dissolvePossible
    private val selectedEdge get() = state.selectedEdge
    private val textBox get() = state.textBox
    private val seeThroughBlocks get() = state.seeThroughBlocks

    private val nodeColor = LorenzColor.BLUE.addOpacity(200)
    private val activeColor = LorenzColor.GREEN.addOpacity(200)
    private val closestColor = LorenzColor.YELLOW.addOpacity(200)

    private val edgeColor = LorenzColor.GOLD.addOpacity(150)
    private val edgeSelectedColor = LorenzColor.DARK_RED.addOpacity(150)

    @HandleEvent(priority = HandleEvent.HIGHEST)
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return
        nodes.forEach { event.drawNode(it) }
        edges.forEach { event.drawEdge(it) }
    }

    @HandleEvent
    private fun onGuiRenderOverlay() {
        if (!isEnabled()) return
        GraphEditor.config.infoDisplay.renderRenderables(buildDisplay(), posLabel = "Graph Info")
    }

    private fun buildDisplay(): List<Renderable> = buildList {
        add("§e§lGraph Editor")
        if (GraphEditor.hideDisabled) {
            add("")
            add("§cDisabled nodes are hidden!")
            add("")
        }

        val config = GraphEditor.config
        if (inTextMode) {
            add("§eExit Text Mode: §6${config.exitKey.fullDisplayName}")
        } else if (inRouteMode) {
            add("§eExit Route Mode: §6${config.exitKey.fullDisplayName}")
        } else {
            add("§eExit Graph Editor: §6${config.exitKey.fullDisplayName}")
        }
        if (!inNodeMoveMode && !inTextMode && !inRouteMode) {
            add("§ePlace: §6${config.placeKey.fullDisplayName}")
            add("§eSelect Nearest: §6${config.selectKey.fullDisplayName}")
            add("§eSelect Looking at: §6${config.selectRaycastKey.fullDisplayName}")
            add("§eConnect Nodes: §6${config.connectKey.fullDisplayName}")
            add("§eNavigate to Node: §6${config.dijkstraKey.fullDisplayName}")
            add("§eVision: §6${config.throughBlocksKey.fullDisplayName}")
            add("§eSave: §6${config.saveKey.fullDisplayName}")
            add("§eLoad: §6${config.loadKey.fullDisplayName}")
            add("§eClear: §6${config.clearKey.fullDisplayName}")
            add("§eFeedback Mode: §6${config.tutorialKey.fullDisplayName}")
            GraphEditorHistory.addDisplayLines(this)
            add(" ")
            if (activeNode != null) {
                add("§eText Mode: §6${config.textKey.fullDisplayName}")
                add("§eRoute Mode: §6${config.routeKey.fullDisplayName}")
                if (dissolvePossible) add("§eDissolve: §6${config.dissolveKey.fullDisplayName}")
                if (selectedEdge != null) {
                    add("§eSplit: §6${config.splitKey.fullDisplayName}")
                    add("§eCycle Direction: §6${config.edgeCycle.fullDisplayName}")
                }
            }
        }

        if (!inTextMode && !inRouteMode && activeNode != null) {
            add("§eMove Node: §6${config.editKey.fullDisplayName}")
        }

        if (inNodeMoveMode) {
            add("§ex+ §6${Wasd.w.displayName}")
            add("§ex- §6${Wasd.s.displayName}")
            add("§ez+ §6${Wasd.a.displayName}")
            add("§ez- §6${Wasd.d.displayName}")
            add("§ey+ §6${Wasd.up.displayName}")
            add("§ey- §6${Wasd.down.displayName}")
        }
        if (inTextMode || inRouteMode) {
            add("§eFormat: ${textBox.finalText()}")
            add("§eRaw:     ${textBox.editText(textColor = LorenzColor.YELLOW)}")
        }
    }.map { StringRenderable.from(it) }

    private fun SkyHanniRenderWorldEvent.drawNode(node: GraphingNode) {
        if (!node.rendering) return
        if (GraphEditor.hideDisabled && !node.enabled) return
        this.drawWaypointFilled(
            node.position,
            node.getNodeColor(),
            seeThroughBlocks = seeThroughBlocks,
            minimumAlpha = 0.2f,
            inverseAlphaScale = true,
        )

        val showTextAlways = seeThroughBlocks || node.distanceSqToPlayer() < 100

        fun draw(text: String, yOff: Float) {
            this.drawDynamicText(
                node.position,
                text,
                scaleMultiplier = 0.8,
                seeThroughBlocks = showTextAlways,
                smallestViewDistance = 12.0,
                ignoreY = true,
                yOff = yOff,
                maxDistance = 80,
            )
        }

        if (node.extraWeight != 0) {
            val sign = if (node.extraWeight > 0) "+" else ""
            draw("§eWeight: $sign${node.extraWeight}", yOff = -45f)
        }

        if (!node.enabled) {
            draw("§cDisabled", yOff = -30f)
        }

        val nodeName = if (inTextMode && node == activeNode) {
            textBox.finalText().ifEmpty { null }
        } else {
            node.name
        }
        if (nodeName != null) {
            draw(nodeName, yOff = -15f)
        }

        val editingRoute = inRouteMode && node == activeNode
        val routeName = if (editingRoute) {
            textBox.finalText().ifEmpty { null }
        } else {
            node.route
        }
        routeName?.let { route ->
            val routeText = if (editingRoute) route else node.routeIndex?.let { "$route §7#$it" } ?: route
            draw(routeText, yOff = -60f)
        }

        val tags = node.tags
        if (tags.isEmpty()) return
        val tagText = tags.joinToString(" §f+ ") { it.displayName }
        draw(tagText, yOff = 0f)
    }

    private fun SkyHanniRenderWorldEvent.drawEdge(edge: GraphingEdge) {
        if (!edge.node1.rendering && !edge.node2.rendering) return
        val color = when {
            selectedEdge == edge -> edgeSelectedColor
            else -> edge.networkColor ?: edgeColor
        }

        draw3DLine(
            edge.node1.position.add(0.5, 0.5, 0.5),
            edge.node2.position.add(0.5, 0.5, 0.5),
            color,
            7,
            !seeThroughBlocks,
        )
        if (edge.direction != EdgeDirection.BOTH) {
            drawDirection(edge, color)
        }
    }

    private fun SkyHanniRenderWorldEvent.drawDirection(edge: GraphingEdge, color: Color) {
        val lineVec = edge.node2.position - edge.node1.position
        val center = edge.node1.position + lineVec / 2.0
        val quad1 = edge.node1.position + lineVec / 4.0
        val quad2 = edge.node1.position + lineVec * (3.0 / 4.0)

        val pyramidSize =
            lineVec.normalize().times(min(lineVec.length() / 10.0, 1.0)) * (if (edge.direction == EdgeDirection.ONE_TO_TWO) 1.0 else -1.0)

        val lineOffsetVec = LorenzVec(0.5, 0.5, 0.5)

        fun pyramidDraw(
            pos: LorenzVec,
        ) {
            this.drawPyramid(
                pos + lineOffsetVec + pyramidSize,
                pos + lineOffsetVec,
                pos.crossProduct(lineVec).normalize().times(pyramidSize.length() / 2.5) + pos + lineOffsetVec,
                color,
            )
        }

        pyramidDraw(center)
        pyramidDraw(quad1)
        pyramidDraw(quad2)
    }

    private fun GraphingNode.getNodeColor() = when (this) {
        activeNode -> if (this == closestNode) ColorUtils.blendRGB(activeColor, closestColor, 0.5) else activeColor
        closestNode -> closestColor
        else -> nodeColor
    }

    private val KeyMapping.displayName get() = key.fullDisplayName

    private fun isEnabled() = GraphEditor.isEnabled()
}
