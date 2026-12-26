package at.hannibal2.skyhanni.features.misc.pathfind

import at.hannibal2.skyhanni.api.NpcApi
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.IslandGraphs.pathFind
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.WarpApi
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNode
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import java.awt.Color

object CrossIslandNavigation {

    private val defaultColor get() = LorenzColor.DARK_PURPLE.toColor()

    /**
     * Navigate to a position on a specific island.
     *
     * Automatically warps to the island if necessary.
     */
    fun navigateTo(
        island: IslandType,
        position: LorenzVec,
        label: String = "Target",
        nodeName: String? = null,
        color: Color = defaultColor,
        condition: () -> Boolean = { true },
        onFinish: () -> Unit = {},
    ) {
        if (SkyBlockUtils.currentIsland == island) {
            startNavigation(
                position = position,
                label = label,
                nodeName = nodeName,
                color = color,
                condition = condition,
                onFinish = onFinish,
            )
            return
        }

        WarpApi.sendWarpMessage(
            position = position,
            island = island,
            shouldRetry = true,
            onWarp = {
                startNavigation(
                    position = position,
                    label = label,
                    nodeName = nodeName,
                    color = color,
                    condition = condition,
                    onFinish = onFinish,
                )
            },
            onFail = {
                ChatUtils.chat(
                    "§7Could not find a working warp to §a${island.displayName}§7."
                )
            },
        )
    }

    /**
     * Navigate to multiple positions on a specific island.
     *
     * Warps only once, then navigates through all targets.
     */
    fun navigateAll(
        island: IslandType,
        positions: List<LorenzVec>,
        targetName: String = "Target",
        color: Color = defaultColor,
        condition: () -> Boolean = { true },
        onFinish: () -> Unit = {},
    ) {
        if (positions.isEmpty()) {
            ChatUtils.userError("There are no navigation targets.")
            return
        }

        fun start() {
            val graph = IslandGraphs.currentIslandGraph ?: return
            val nodes = positions.map { position ->
                graph.getNearestNode(position)
            }

            NavigateAllApi.navigateAll(
                nodes,
                targetName = targetName,
                color = color,
                onFinish = onFinish,
                continueNavigationCondition = None,
                condition = condition,
            )
        }

        if (SkyBlockUtils.currentIsland == island) {
            start()
            return
        }

        WarpApi.sendWarpMessage(
            position = positions.first(),
            island = island,
            shouldRetry = true,
            onWarp = ::start,
            onFail = {
                ChatUtils.chat(
                    "§7Could not find a working warp to §a${island.displayName}§7."
                )
            },
        )
    }

    /**
     * Navigate to an NPC using its name.
     *
     * Prefers an NPC on the current island.
     * If the NPC exists on multiple other islands, asks the user to
     * specify an island instead.
     */
    fun navigateToNpc(
        name: String,
        color: Color = defaultColor,
    ) {
        val matches = NpcApi.getAllNpcs()
            .flatMap { [island, npcs] ->
                npcs.entries
                    .filter { [npcName, _] ->
                        npcName.equals(name, ignoreCase = true)
                    }
                    .map { [npcName, position] ->
                        Triple(island, npcName, position)
                    }
            }

        if (matches.isEmpty()) {
            ChatUtils.userError("NPC §a'$name' §ccould not be found.")
            return
        }

        val currentIslandMatch = matches.firstOrNull {
            it.first == SkyBlockUtils.currentIsland
        }

        val match = currentIslandMatch ?: matches.singleOrNull()

        if (match == null) {
            val islands = matches
                .map { it.first.displayName }
                .distinct()

            ChatUtils.userError(
                "NPC §a'$name' §cexists on multiple islands: " +
                    islands.joinToString(", ") +
                    ". Please specify an island."
            )
            return
        }

        val [island, npcName, position] = match

        navigateTo(
            island = island,
            position = position,
            label = npcName,
            nodeName = npcName,
            color = color,
        )
    }

    private fun startNavigation(
        position: LorenzVec,
        label: String,
        nodeName: String?,
        color: Color,
        condition: () -> Boolean,
        onFinish: () -> Unit,
    ) {
        val graph = IslandGraphs.currentIslandGraph ?: return
        val npcNodes = graph.getNodesWithTags(NPC)

        val node = getClosestNode(
            graph = graph,
            candidateNodes = npcNodes,
            position = position,
            nodeName = nodeName,
        )

        node.pathFind(
            label = label,
            color = color,
            condition = condition,
            onFound = onFinish,
        )
    }

    private fun getClosestNode(
        graph: Graph,
        candidateNodes: List<GraphNode>,
        position: LorenzVec,
        nodeName: String?,
    ): GraphNode {
        val namedNode = nodeName?.let { name ->
            candidateNodes
                .filter { it.name.equals(name, ignoreCase = true) }
                .minByOrNull { it.position.distanceSq(position) }
        }

        return namedNode ?: graph.getNearestNode(position)
    }
}
