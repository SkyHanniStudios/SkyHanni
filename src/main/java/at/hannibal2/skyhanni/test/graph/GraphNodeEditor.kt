package at.hannibal2.skyhanni.test.graph

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.GraphUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.KeyboardManager
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.addSeparators
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sortedDesc
import at.hannibal2.skyhanni.utils.collection.RenderableCollectionUtils.addString
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.ScrollValue
import at.hannibal2.skyhanni.utils.renderables.SearchTextInput
import at.hannibal2.skyhanni.utils.renderables.Searchable
import at.hannibal2.skyhanni.utils.renderables.buildSearchableScrollable
import at.hannibal2.skyhanni.utils.renderables.toSearchable
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object GraphNodeEditor {

    private val state get() = GraphEditor.state

    private val scrollValueNodes = ScrollValue()
    private val scrollValueTags = ScrollValue()
    private val textInput = SearchTextInput()
    private var nodesDisplay = emptyList<Renderable>()
    private var lastUpdate = SimpleTimeMark.farPast()
    private val tagsToShow: MutableList<GraphNodeTag> = GraphNodeTag.entries.toMutableList()

    @HandleEvent
    private fun onGuiRenderTop() {
        doRender()
    }

    private fun doRender() {
        if (!isEnabled()) return

        GraphEditor.config.namedNodesList.renderRenderables(
            getNodeNames(),
            posLabel = "Graph Nodes List",
        )
    }

    private fun getNodeNames(): List<Renderable> {
        if (lastUpdate.passedSince() > 250.milliseconds) {
            updateNodeNames()
        }
        return nodesDisplay
    }

    fun updateNodeNames() {
        lastUpdate = SimpleTimeMark.now()
        nodesDisplay = buildList {
            val list = drawNodeNames()
            val total = state.nodes.count { it.name?.isNotBlank() ?: false }
            val shown = list.size
            add(
                Renderable.clickable(
                    "§eGraph Nodes: $shown/$total",
                    tips = listOf("§eClick to toggle node tags!"),
                    onLeftClick = {
                        updateToggleTags()
                    },
                ),
            )
            val height = (shown * 10).coerceAtMost(250)
            if (list.isNotEmpty()) {
                add(list.buildSearchableScrollable(height, textInput, scrollValueNodes, velocity = 10.0))
            }
        }
        updateDisabledNames()
    }

    private fun updateToggleTags() {
        lastUpdate = SimpleTimeMark.now() + 60.seconds
        nodesDisplay = buildList {
            addString("§eToggle Visible Tags")
            val map = mutableMapOf<GraphNodeTag, Int>()
            for (tag in GraphNodeTag.entries) {
                val nodes = state.nodes.count { tag in it.tags }
                map[tag] = nodes
            }
            for (tag in map.sortedDesc().keys) {
                val isVisible = tag in tagsToShow
                val nodes = state.nodes.count { tag in it.tags }
                val visibilityText = if (isVisible) " §aVisible" else " §7Invisible"
                val name = " - ${tag.displayName} §8($nodes nodes) $visibilityText"
                add(
                    Renderable.clickable(
                        name,
                        tips = listOf("§eClick to " + (if (isVisible) "hide" else "show") + " nodes with this tag!"),
                        onLeftClick = {
                            toggleTag(tag)
                            updateToggleTags()
                        },
                    ),
                )
            }
            addString("")
            add(
                Renderable.clickable(
                    "§cGo Back!",
                    tips = listOf("§eClick to go back to the node list!"),
                    onLeftClick = {
                        updateNodeNames()
                    },
                ),
            )
        }

    }

    private fun toggleTag(tag: GraphNodeTag) {
        if (tag in tagsToShow) {
            tagsToShow.remove(tag)
        } else {
            tagsToShow.add(tag)
        }
    }

    private fun updateTagView(node: GraphingNode) {
        lastUpdate = SimpleTimeMark.now() + 60.seconds
        nodesDisplay = buildList {
            val list = drawTagNames(node)
            val size = list.size
            addString("§eGraph Nodes: $size")
            val height = (size * 10).coerceAtMost(250)
            if (list.isNotEmpty()) {
                add(Renderable.scrollList(list, height, scrollValueTags, velocity = 10.0))
            }
        }
    }

    private fun drawTagNames(node: GraphingNode): List<Renderable> = buildList {
        addString("§eChange tag for node '${node.name}§e'")
        addString("")

        for (tag in GraphNodeTag.entries.filter { it in node.tags || checkIsland(it) }) {
            val state = if (tag in node.tags) "§aYES" else "§cNO"
            val name = state + " §r" + tag.displayName
            add(createTagName(name, tag, node))
        }
        addString("")
        add(
            Renderable.clickable(
                "§cGo Back!",
                tips = listOf("§eClick to go back to the node list!"),
                onLeftClick = {
                    updateNodeNames()
                },
            ),
        )
    }

    private fun checkIsland(tag: GraphNodeTag): Boolean {
        val islandMatches = tag.onlyIsland?.let {
            it == SkyBlockUtils.currentIsland
        } ?: tag.onlyIslands?.isInIsland() ?: true

        val skyblockMatches = tag.onlySkyblock?.let {
            it == SkyBlockUtils.inSkyBlock
        } ?: true

        return islandMatches && skyblockMatches
    }

    private fun createTagName(
        name: String,
        tag: GraphNodeTag,
        node: GraphingNode,
    ) = Renderable.clickable(
        name,
        tips = listOf(
            "Tag ${tag.name}",
            "§7${tag.description}",
            "",
            "§eClick to set tag for ${node.name} to ${tag.name}!",
        ),
        onLeftClick = {
            if (tag in node.tags) {
                node.tags.remove(tag)
            } else {
                node.tags.add(tag)
            }
            updateTagView(node)
        },
    )

    private fun drawNodeNames(): List<Searchable> = buildList {
        for ([node, distance] in state.nodes.map {
            it to it.distanceSqToPlayer()
        }.sortedBy { it.second }) {
            if (node.tags.isNotEmpty()) {
                if (!node.tags.any { it in tagsToShow }) continue
            }
            val name = if (state.inTextMode && node == state.activeNode) {
                state.textBox.finalText().takeIf { it.isNotBlank() }
            } else {
                node.name?.takeIf { it.isNotBlank() }
            } ?: continue
            val color = if (node == state.activeNode) "§a" else "§7"
            val distanceFormat = sqrt(distance).toInt().addSeparators()
            val tagText = node.tags.let { tags ->
                if (tags.isEmpty()) {
                    " §cNo tag§r"
                } else {
                    val text = node.tags.joinToString(", ") { it.internalName }
                    " §f($text)"
                }
            }

            val text = "${color}Node §r$name$tagText §7[$distanceFormat]"
            add(createNodeTextLine(text, name, node))
        }
    }

    private fun createNodeTextLine(
        text: String,
        name: String,
        node: GraphingNode,
    ): Searchable = Renderable.clickable(
        text,
        tips = buildList {
            add("Node '$name'")
            add("")

            if (node.tags.isNotEmpty()) {
                add("Tags: ")
                for (tag in node.tags) {
                    add(" §8- §r${tag.displayName}")
                }
                add("")
            }

            add("§eClick to select/deselect this node!")
            add("§e${KeyboardManager.getModifierKeyName()}-Click to edit the tags for this node!")

        },
        onLeftClick = {
            if (KeyboardManager.isModifierKeyDown()) {
                updateTagView(node)
            } else {
                state.activeNode = node
                updateNodeNames()
            }
        },
    ).toSearchable(name)

    private var disabledLocations = emptySet<LorenzVec>()

    fun handleDisabled(graph: Graph) {
        val newDisabled = mutableSetOf<LorenzVec>()
        for (node in graph) {
            if (!node.enabled) {
                newDisabled.add(node.position)
            }
        }

        disabledLocations = newDisabled
        updateDisabledNames()
    }

    private fun updateDisabledNames() {
        for (node in state.nodes) {
            node.enabled = node.position !in disabledLocations
        }
    }

    fun getWeight() {
        val node = state.activeNode ?: run {
            ChatUtils.userError("No node selected!")
            return
        }
        ChatUtils.chat("Extra weight of this node: §e${node.extraWeight}")
    }

    fun setWeight(weight: Int) {
        val node = state.activeNode ?: run {
            ChatUtils.userError("No node selected!")
            return
        }
        GraphEditorHistory.save("set weight ${node.id}")
        node.extraWeight = weight
        ChatUtils.chat("Set extra weight to §e$weight§e.")
    }

    fun setRoute(route: String, insertIndex: Int? = null) {
        val node = state.activeNode ?: run {
            ChatUtils.userError("No node selected!")
            return
        }
        val routeNodes = state.nodes
            .filter { isSameRoute(it.route, route) }
            .sortedBy { it.routeIndex ?: Int.MAX_VALUE }
            .toMutableList()
        if (isSameRoute(node.route, route) && node.routeIndex != null) {
            val currentIndex = routeNodes.indexOf(node) + 1
            val targetIndex = insertIndex?.coerceIn(1, routeNodes.size)
            val storedRoute = node.route ?: route
            val routeTextChanged = storedRoute != route
            if (!routeTextChanged && (targetIndex == null || targetIndex == currentIndex)) {
                GraphEditor.feedback("This node is already on route ${node.route} §7#${node.routeIndex}")
                return
            }
            GraphEditorHistory.save(if (routeTextChanged) "changed route ${node.id}" else "moved route ${node.id}")
            if (routeTextChanged) {
                routeNodes.forEach { it.route = route }
            }
            if (targetIndex == null || targetIndex == currentIndex) {
                GraphEditor.feedback("Changed route to $route")
                return
            }
            routeNodes.remove(node)
            routeNodes.add(targetIndex - 1, node)
            routeNodes.forEachIndexed { index, routeNode -> routeNode.routeIndex = index + 1 }
            GraphEditor.feedback("Moved node in route $route §7#$targetIndex")
            return
        }
        GraphEditorHistory.save("set route ${node.id}")
        val existingRoute = routeNodes.firstOrNull()?.route
        val oldRoute = node.route
        routeNodes.remove(node)
        val targetIndex = insertIndex?.coerceIn(1, routeNodes.size + 1) ?: (routeNodes.size + 1)
        routeNodes.add(targetIndex - 1, node)
        node.route = existingRoute ?: route
        routeNodes.forEachIndexed { index, routeNode -> routeNode.routeIndex = index + 1 }
        if (oldRoute != null && !isSameRoute(oldRoute, route)) {
            normalizeRouteIndexes(oldRoute)
        }
        GraphEditor.feedback("Added node to route ${node.route} §7#${node.routeIndex}")
    }

    fun removeRoute() {
        val node = state.activeNode ?: run {
            ChatUtils.userError("No node selected!")
            return
        }
        val route = node.route ?: run {
            GraphEditor.feedback("This node is not on a route.")
            return
        }
        GraphEditorHistory.save("removed route ${node.id}")
        node.route = null
        node.routeIndex = null
        normalizeRouteIndexes(route)
        GraphEditor.feedback("Removed node from route $route")
    }

    fun normalizeRouteIndexes(route: String) {
        state.nodes
            .filter { isSameRoute(it.route, route) }
            .sortedBy { it.routeIndex ?: Int.MAX_VALUE }
            .forEachIndexed { index, node -> node.routeIndex = index + 1 }
    }

    private fun isSameRoute(first: String?, second: String): Boolean =
        first != null && GraphEditorErrorFinder.normalizeRouteName(first) ==
            GraphEditorErrorFinder.normalizeRouteName(second)

    private fun isEnabled() = GraphEditor.isEnabled()
}
