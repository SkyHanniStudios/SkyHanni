package at.hannibal2.skyhanni.features.misc.pathfind

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierUtils
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNode
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.StringUtils

@SkyHanniModule
object NavigateAllCommand {

    private val allowedMultiNavigationTags = setOf(
        GraphNodeTag.HOPPITY,
        GraphNodeTag.RIFT_EFFIGY,
        GraphNodeTag.RIFT_MONTEZUMA,
        GraphNodeTag.CRIMSON_MINIBOSS,
        GraphNodeTag.SPIDER_RELIC,
        GraphNodeTag.END_GOLEM,
        GraphNodeTag.FISHING_HOTSPOT,
        GraphNodeTag.FISHING_WORMHOLE,
        GraphNodeTag.FAIRY_SOUL,
        GraphNodeTag.HIDEONLEAF,
        GraphNodeTag.HIDEONSUN,
        GraphNodeTag.TREE_PROTECTION_ORDER,
        GraphNodeTag.HONEYHIVE,
        GraphNodeTag.SAFARI_BELL,
        GraphNodeTag.HIDEYHO_LOCATION,
        GraphNodeTag.PANGOLIN,
        GraphNodeTag.SANGER,
        GraphNodeTag.FLOOR_DROPS,
    )

    /**
     * Navigate to all nodes that belong to the selected [GraphNodeTag] or ordered route
     */
    private fun startNavigation(input: String) {
        val graph = IslandGraphs.currentIslandGraph ?: run {
            ChatUtils.userError("Graph data for this island not loaded yet.")
            return
        }
        val target = resolveTarget(input, graph) ?: run {
            ChatUtils.userError("$input §cis invalid for navigation on this island!")
            return
        }

        NavigateAllApi.navigateAll(
            nodes = target.nodes,
            targetName = target.targetName,
            color = target.color.toColor(),
            onFinish = {
                ChatUtils.chat("Reached all ${StringUtils.pluralize(target.nodes.size, target.targetName, withNumber = true)}§e.")
            },
            continueNavigationCondition = NavigationCondition.None,
            condition = { true },
            optimizeRoute = target.optimizeRoute,
        )
    }

    private fun resolveTarget(input: String, graph: Graph): NavigationTarget? {
        getValidTags(graph)
            .firstOrNull { it.cleanName.matchesArgument(input) }
            ?.let { tag ->
                return NavigationTarget(
                    nodes = graph.getNodesWithTags(tag),
                    targetName = tag.displayName,
                    color = tag.color,
                    optimizeRoute = true,
                )
            }

        graph.getRoutes()
            .firstOrNull { it.cleanName.matchesArgument(input) }
            ?.let { route ->
                return NavigationTarget(
                    nodes = route.nodes,
                    targetName = route.displayName,
                    color = route.color,
                    optimizeRoute = false,
                )
            }

        return null
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shnavigateall") {
            description = "Use the path finder to go to all locations of a type"
            aliases = listOf("shnavall")

            argCallback(
                "target",
                BrigadierArguments.greedyString(),
                BrigadierUtils.dynamicSuggestionProvider { getValidTargetNames() },
            ) { input ->
                startNavigation(input)
            }
            literalCallback("skip") {
                NavigateAllApi.handleSkip()
            }
            literalCallback("stop") {
                IslandGraphs.manualCancel()
            }
            literalCallback("undo") {
                NavigateAllApi.handleUndo()
            }
            simpleCallback {
                ChatUtils.userError("Usage: /shnavigateall <location type>")
            }
        }
    }

    private fun getValidTags(graph: Graph): List<GraphNodeTag> {
        val activeTags = graph.getActiveNodeTags()
        return activeTags.filter { it in allowedMultiNavigationTags }
    }

    private fun getValidTargetNames(): List<String> {
        val graph = IslandGraphs.currentIslandGraph ?: return emptyList()

        val tags = getValidTags(graph).map { it.cleanName }
        val routes = graph.getRoutes().map { it.cleanName }

        return (tags + routes).distinct()
    }

    private fun String.matchesArgument(input: String): Boolean =
        trim().replace(" ", "_").equals(
            input.trim().replace(" ", "_"),
            ignoreCase = true,
        )

    private data class NavigationTarget(
        val nodes: List<GraphNode>,
        val targetName: String,
        val color: LorenzColor,
        val optimizeRoute: Boolean,
    )
}
