package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.SkyHanniMod.launchCoroutine
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.commands.CommandCategory
import at.hannibal2.skyhanni.config.commands.CommandRegistrationEvent
import at.hannibal2.skyhanni.config.commands.brigadier.BrigadierArguments
import at.hannibal2.skyhanni.data.jsonobjects.repo.IslandGraphSettingsJson
import at.hannibal2.skyhanni.data.model.graph.Graph
import at.hannibal2.skyhanni.data.model.graph.GraphNode
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.data.navigation.PathRenderer
import at.hannibal2.skyhanni.data.repo.SkyHanniRepoManager
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.IslandGraphReloadEvent
import at.hannibal2.skyhanni.events.IslandJoinEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.features.misc.pathfind.IslandAreaBackend
import at.hannibal2.skyhanni.features.misc.pathfind.IslandAreaFeatures
import at.hannibal2.skyhanni.features.misc.pathfind.NavigateAllApi
import at.hannibal2.skyhanni.features.misc.pathfind.NavigationFeedback
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.GraphUtils
import at.hannibal2.skyhanni.utils.GraphUtils.distanceSqToPlayer
import at.hannibal2.skyhanni.utils.GraphUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.GraphUtils.playerPosition
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.chat.TextHelper.asComponent
import at.hannibal2.skyhanni.utils.chat.TextHelper.onClick
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.sorted
import at.hannibal2.skyhanni.utils.compat.hover
import at.hannibal2.skyhanni.utils.compat.normalizeAsArray
import at.hannibal2.skyhanni.utils.coroutines.CoroutineSettings
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.player.LocalPlayer
import java.awt.Color
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * TODO
 * benefits of every island graphs:
 * global:
 * 	races (end, park, winter, dungeon hub)
 * 	jump pads between servers
 * 	ring of love/romeo juliet quest
 * 	death location
 * 	% of island discovered (every node was most closest node at least once)
 * hub:
 * 	diana
 * farming:
 * 	pelt farming area
 * rift:
 * 	eyes
 * 	big quests
 * 	blood effigies
 * spider:
 * 	relicts + throw spot
 * dwarven mines:
 * 	emissary
 * 	commission areas
 * 	events: raffle, goblin slayer, donpieresso
 * deep
 * 	path to the bottom (Rhys NPC) (replace in DeepCavernsGuide.kt)
 * end
 * 	golem spawn
 * 	dragon death spot
 * crimson
 *  vanquisher path
 *  area mini bosses
 *  daily quests
 *  intro tutorials with elle
 *  fishing spots
 * mineshaft
 *  different types mapped out
 *  paths to ladder and possible corpse locations, and known corpse locations
 *
 * Additional global things:
 *  use custom graphs for your island/garden
 *  suggest using warp points if closer
 *  support cross island paths (have a list of all node names in all islands)
 *
 * Changes in graph editor:
 * 	toggle distance to node by node path length, instead of eye of sight length
 * 	press test button again to enable "true test mode", with hiding other stuff
 * 	option to compare two graphs, and store multiple graphs in the edit mode in parallel
 */

@SkyHanniModule
object IslandGraphs {

    private const val TARGET_REACHED_DISTANCE_SQ = 9.0
    private const val ON_PATH_MAX_DISTANCE_SQ = 49.0
    private const val FAST_MOVEMENT_THRESHOLD = 20.0
    private const val NEARBY_NODE_CACHE_SIZE = 20
    private const val DEFAULT_NODE_SEARCH_RADIUS = 100.0
    private val GRAPH_RELOAD_DELAY = 500.milliseconds
    private val CLOSEST_NODE_CACHE_TTL = 1.seconds
    private val MAX_WORLD_CHANGE_TO_JOIN_DELAY = 5.seconds

    var currentIslandGraph: Graph? = null
        private set
    var lastLoadedIslandType = "nothing"
    private var lastLoadedTime = SimpleTimeMark.farPast()

    /**
     * State of the latest load or clear.
     * Stays LOADING during a reload that still shows the old graph, [graphState] then reports LOADED.
     */
    private var rawGraphState = GraphState.NOT_LOADED

    // bumped to discard the results of older loads, main thread only
    private var loadId = 0

    // true from a world change until the island join that follows it, island loads are skipped until then
    private var worldChangedSinceJoin = false
    private var lastWorldChange = SimpleTimeMark.farPast()

    val graphState: GraphState
        get() = if (currentIslandGraph != null) GraphState.LOADED else rawGraphState

    enum class GraphState {
        NOT_LOADED,
        LOADING,
        LOADED,
        // listed in ignoredIslandTypes
        IGNORED,
        // no repo file
        MISSING,
        // repo file failed to load or parse
        BROKEN,
    }

    /**
     * Player message for when [currentIslandGraph] is null.
     * Raises an error report when the graph is still NOT_LOADED in SkyBlock longer than [MAX_WORLD_CHANGE_TO_JOIN_DELAY] after a world change.
     */
    fun missingGraphMessage(): String {
        val stuck = graphState == GraphState.NOT_LOADED && SkyBlockUtils.inSkyBlock &&
            lastWorldChange.passedSince() > MAX_WORLD_CHANGE_TO_JOIN_DELAY
        if (stuck) {
            ErrorManager.logErrorStateWithData(
                "Island graph did not load after the last island switch",
                "no island join after a world change",
                "island" to SkyBlockUtils.currentIsland,
                "last world change" to lastWorldChange.passedSince(),
            )
        }
        val loading = when (graphState) {
            LOADING -> true
            NOT_LOADED -> SkyBlockUtils.inSkyBlock && !stuck
            else -> false
        }
        return if (loading) "Graph data for this island is still loading." else "This island has no graph data."
    }

    var disabledNodesReason: String? = null
        private set

    fun disableNodes(reason: String, center: LorenzVec, radius: Double) {
        disabledNodesReason = reason
        for (node in getGraph().filter { it.position.distance(center) < radius }) {
            node.enabled = false
        }
    }

    fun enableAllNodes() {
        disabledNodesReason = null
        val graph = currentIslandGraph ?: return
        graph.forEach { it.enabled = true }
    }

    var closestNode: GraphNode? = null
        private set

    private var cachedNearbyNodes = emptyList<GraphNode>()
    private var lastCacheUpdate = SimpleTimeMark.farPast()

    private var currentTarget: LorenzVec? = null

    var currentTargetNode: GraphNode? = null
        private set

    private var navigationLabel = ""
    private var lastDisplayedDistance = 0.0
    private var totalDistance = 0.0
    private var pathColor = Color.WHITE
    private var allowRerouting = false
    private var onFound: () -> Unit = {}
    private var onManualCancel: () -> Unit = {}
    private var goal: GraphNode? = null
        set(value) {
            prevGoal = field
            field = value
        }
    private var prevGoal: GraphNode? = null

    private var pathRenderer: PathRenderer? = null
    private var activeCondition: () -> Boolean = { true }
    private var inGlaciteTunnels: Boolean? = null
    private var ignoredIslandTypes = emptySet<IslandType>()

    private val patternGroup = RepoPattern.group("data.island.navigation")

    /**
     * REGEX-TEST: Dwarven Base Camp
     * REGEX-FAIL: Forge
     * REGEX-TEST: Fossil Research Center
     */
    private val glaciteTunnelsPattern by patternGroup.pattern(
        "glacitetunnels",
        "Glacite Tunnels|Dwarven Base Camp|Great Glacite Lake|Fossil Research Center",
    )

    @HandleEvent
    private fun onRepoReload(event: RepositoryReloadEvent) {
        // read during the event, so a failure counts toward this reload's repo errors
        val data = event.getConstant<IslandGraphSettingsJson>("misc/IslandGraphSettings")
        // the event runs off the main thread
        DelayedRun.runNextTick {
            ignoredIslandTypes = data.ignoredIslandTypes
            if (SkyBlockUtils.inSkyBlock) {
                loadIsland(SkyBlockUtils.currentIsland)
            }
        }
    }

    @HandleEvent
    private fun onIslandJoin(event: IslandJoinEvent) {
        if (!worldChangedSinceJoin) {
            ErrorManager.logErrorStateWithData(
                "Island graph noticed an island switch in an unexpected order",
                "island join without a world change before it",
                "island" to event.island,
                "previous island" to event.previousIsland,
                "last world change" to lastWorldChange.passedSince(),
            )
        }
        worldChangedSinceJoin = false
        enableAllNodes()
        if (event.island == IslandType.NONE) return
        loadIsland(event.island)
    }

    @HandleEvent
    private fun onWorldChange() {
        worldChangedSinceJoin = true
        lastWorldChange = SimpleTimeMark.now()
        // area changes are skipped during the switch, the next one in the mines has to reload
        inGlaciteTunnels = null
        clearGraph(NOT_LOADED)
        if (currentTarget != null) {
            NavigationFeedback.sendPathFindMessage("§e[SkyHanni] Navigation stopped because of world switch!", force = true)
        }
        resetNavigation()
    }

    private fun isGlaciteTunnelsArea(area: String?): Boolean = glaciteTunnelsPattern.matches(area)

    @HandleEvent
    private fun onScoreboardAreaChange() {
        // only the island join loads during a switch, a load started here could outlive a switch that leaves SkyBlock
        if (worldChangedSinceJoin) return
        if (!IslandType.DWARVEN_MINES.isInIsland()) {
            inGlaciteTunnels = null
            return
        }

        // can not use IslandAreas for area detection here. It HAS TO be the scoreboard
        val now = isGlaciteTunnelsArea(SkyBlockUtils.scoreboardArea)
        if (inGlaciteTunnels != now) {
            inGlaciteTunnels = now
            loadDwarvenMines()
        }
    }

    fun loadLobby(lobby: String) {
        // not gated, worldChangedSinceJoin stays true for the whole lobby stay
        reloadFromJson(lobby)
    }

    private fun loadDwarvenMines() {
        // can not use IslandAreas for area detection here. It HAS TO be the scoreboard
        if (isGlaciteTunnelsArea(SkyBlockUtils.scoreboardArea)) {
            reloadFromJson("GLACITE_TUNNELS")
        } else {
            reloadFromJson("DWARVEN_MINES")
        }
    }

    private fun loadIsland(newIsland: IslandType) {
        // only the island join loads during a switch, a load started here could outlive a switch that leaves SkyBlock
        if (worldChangedSinceJoin) return
        if (newIsland == NONE) {
            clearGraph(NOT_LOADED)
            return
        }
        if (newIsland == DWARVEN_MINES) {
            loadDwarvenMines()
            return
        }

        // TODO custom behaviour for mineshaft or catacombs, private island, or garden

        if (newIsland in ignoredIslandTypes) {
            clearGraph(IGNORED)
            return
        }

        reloadFromJson(newIsland.name)
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Island Graphs")
        val islandType = SkyBlockUtils.currentIsland.name
        val isPersonal = IslandTypeTag.PERSONAL_ISLAND.isInIsland()
        val important = SkyBlockUtils.inSkyBlock && lastLoadedIslandType != islandType && !isPersonal
        val list = buildList {
            add("")
            if (important) {
                add("wrong island!")
            } else {
                if (isPersonal) {
                    add("disabled on $islandType")
                } else {
                    add("island is correct!")
                }
            }
            add("")
            add("lastLoadedIslandType: $lastLoadedIslandType")
            if (important) {
                add("current islandType: $islandType")
            }

            add("")
            add("lastLoadedTime: ${lastLoadedTime.passedSince()}")
            if (important) {
                add("last world switch: ${SkyBlockUtils.lastWorldSwitch.passedSince()}")
            }

            add("")
            add("currentIslandGraph is null: ${currentIslandGraph == null}")
            add("graphState: $graphState (raw: $rawGraphState)")
        }
        if (important) {
            event.addData(list)
        } else {
            event.addIrrelevant(list)
        }
    }

    private fun reloadFromJson(islandName: String) {
        lastLoadedIslandType = islandName
        lastLoadedTime = SimpleTimeMark.now()
        val id = ++loadId
        rawGraphState = LOADING
        CoroutineSettings("load island graph data for $islandName", withIOContext = true).launchCoroutine {
            try {
                val graph = SkyHanniRepoManager.getRepoDataOrNullAsync<Graph>("constants/island_graphs", islandName, gson = Graph.gson)
                DelayedRun.runNextTick { applyLoadResult(id, islandName, graph) }
            } catch (e: Error) {
                DelayedRun.runNextTick { applyLoadFailure(id, islandName, e) }
            }
        }
    }

    private fun applyLoadResult(id: Int, fileName: String, graph: Graph?) {
        // replaced by a newer load, a cleared graph or an editor graph
        if (id != loadId) return
        if (graph == null) {
            clearGraph(MISSING)
            SkyHanniRepoManager.logger.warn("Island graph file '$fileName' not found")
            return
        }
        IslandAreaFeatures.display = null
        applyGraph(graph)
    }

    private fun applyLoadFailure(id: Int, fileName: String, e: Error) {
        if (id != loadId) return
        clearGraph(BROKEN)
        SkyHanniRepoManager.logger.error("Failed to load island graph '$fileName': ${e.cause ?: e}")
        if (SkyBlockUtils.debug) {
            ErrorManager.logErrorWithData(
                e,
                "failed to load graph data for island $fileName",
                "island name" to fileName,
            )
        }
    }

    private fun clearGraph(state: GraphState) {
        loadId++
        currentIslandGraph = null
        rawGraphState = state
    }

    /** For graphs that do not come from the repo, such as the graph editor. Discards any running load. Main thread only. */
    fun setNewGraph(graph: Graph) {
        loadId++
        applyGraph(graph)
    }

    private fun applyGraph(graph: Graph) {
        currentIslandGraph = graph
        rawGraphState = LOADED
        if (currentTarget != null) {
            DelayedRun.runDelayed(GRAPH_RELOAD_DELAY) {
                processNavigation()
                handleMovementUpdate()
            }
        }

        // calling various update functions to make switching between deep caverns and glacite tunnels bearable
        processNavigation()
        IslandGraphReloadEvent(graph).post()
    }

    private fun resetNavigation() {
        stopNavigation()
        closestNode = null
        cachedNearbyNodes = emptyList()
        lastCacheUpdate = SimpleTimeMark.farPast()
    }

    /**
     * calling before [at.hannibal2.skyhanni.test.graph.GraphEditor], so that we always have the latest playerPosition.
     */
    @HandleEvent(priority = -1)
    private fun onTick(event: SkyHanniTickEvent) {
        GraphUtils.updatePlayerPosition()
        if (currentIslandGraph == null) return
        if (event.isMod(2)) {
            // TODO add dev config toggle to disable
            refreshNavigation()
        }
        updateNavigationProgress()
    }

    fun refreshNavigation(force: Boolean = false) {
        if (force) {
            closestNode = null
        }
        processNavigation()
        handleMovementUpdate()
        pathRenderer?.updateNearSegment()
    }

    private fun processNavigation() {
        GraphUtils.updatePlayerPosition()
        currentTarget?.let {
            if (distanceSqToPlayer(it) < TARGET_REACHED_DISTANCE_SQ) {
                NavigationFeedback.sendPathFindMessage("§e[SkyHanni] Navigation reached §r$navigationLabel§e!", force = true)
                resetNavigation()
                onFound()
                return@let
            }
            if (!activeCondition()) {
                NavigationFeedback.sendPathFindMessage("§e[SkyHanni] Navigation stopped!", force = true)
                resetNavigation()
            }
        }

        // Update cache every second for normal movement
        if (lastCacheUpdate.passedSince() > CLOSEST_NODE_CACHE_TTL) {
            updateClosestCache(getGraph())
        }

        val newClosest = cachedNearbyNodes.minByOrNull { it.distanceSqToPlayer() } ?: return
        if (closestNode == newClosest) return
        val newPath = !onCurrentPath()

        closestNode = newClosest
        onClosestNodeChanged()
        if (newPath) {
            findNewPath()
        }
    }

    private fun updateClosestCache(graph: Graph) {
        cachedNearbyNodes = graph.sortedBy { it.distanceSqToPlayer() }.take(NEARBY_NODE_CACHE_SIZE)
        lastCacheUpdate = SimpleTimeMark.now()
    }

    private fun onCurrentPath(): Boolean {
        val renderer = pathRenderer ?: return false
        return renderer.nearestPathDistanceSq() <= ON_PATH_MAX_DISTANCE_SQ
    }

    private fun findNewPath() {
        val goal = goal ?: return
        val closest = closestNode ?: return

        val [path, distance] = GraphUtils.findShortestPathAsGraphWithDistance(closest, goal)
        val first = path.firstOrNull()
        val second = path.getOrNull(1)

        val nodeDistance = first?.distanceToPlayer() ?: 0.0
        if (first != null && second != null) {
            val direct = second.distanceToPlayer()
            val firstPath = first.neighbors[second] ?: 0.0
            val around = nodeDistance + firstPath
            if (direct < around) {
                applyPath(Graph(path.drop(1)) to (distance - firstPath + direct))
                return
            }
        }
        applyPath(path to (distance + nodeDistance))
    }

    private var hasMoved = false

    private fun handleMovementUpdate() {
        if (!hasMoved) return
        hasMoved = false
        if (goal != null) {
            updateNavigationProgress()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityMove(event: EntityMoveEvent<LocalPlayer>) {
        val graph = currentIslandGraph ?: return
        hasMoved = true

        if (event.distance > FAST_MOVEMENT_THRESHOLD) {
            updateClosestCache(graph)
        }
    }

    private fun applyPath(path: Pair<Graph, Double>, setPath: Boolean = true) {
        val [graph] = path.takeIf { it.first.isNotEmpty() } ?: return
        setupPathRenderer(setPath, graph.toList())
    }

    private fun setupPathRenderer(setPath: Boolean = true, nodes: List<GraphNode>) {
        if (setPath) {
            pathRenderer = PathRenderer(Graph(nodes), pathColor, currentTarget ?: error("target is null"))
            pathRenderer?.updateNearSegment()
        }
        updateNavigationProgress()
    }

    private fun onClosestNodeChanged() {
        // TODO create an event
        IslandAreaBackend.nodeMoved()
        if (allowRerouting) {
            tryRerouting()
        }
    }

    private fun tryRerouting() {
        val target = currentTargetNode ?: return
        val closest = closestNode ?: return
        val map = GraphUtils.findAllShortestDistances(closest).distances.filter { it.key.sameNameAndTags(target) }
        val newTarget = map.sorted().keys.firstOrNull() ?: return
        if (newTarget != target) {
            ChatUtils.debug("Rerouting navigation...")
            newTarget.pathFind(navigationLabel, pathColor, onFound, allowRerouting = true, condition = activeCondition)
        }
    }

    /**
     * Resets the navigation state silently. Aborting an active navigation and telling the player about it
     * is up to the caller.
     */
    fun stopNavigation() {
        currentTarget = null
        goal = null
        pathRenderer = null
        currentTargetNode = null
        navigationLabel = ""
        totalDistance = 0.0
        lastDisplayedDistance = 0.0
        NavigationFeedback.setNavInactive()
    }

    fun manualCancel() {
        val hadOwnTarget = currentTarget != null
        if (!hadOwnTarget && !NavigateAllApi.currentlyNavigating) {
            ChatUtils.userError("No navigation is currently active.")
            return
        }

        // sent before stopNavigation(), which marks the feedback as inactive
        NavigationFeedback.sendPathFindMessage("§e[SkyHanni] Navigation stopped!", force = true)
        stopNavigation()
        NavigateAllApi.handleStop()
        if (hadOwnTarget) onManualCancel()
    }

    /**
     * Activates pathfinding, with this graph node as goal.
     *
     * @param label The name of the navigation goal in chat.
     * @param color The color of the lines in world.
     * @param onFound The callback that gets fired when the goal is reached.
     * @param allowRerouting When a different node with same name and tags as the original goal is closer to the player, starts routing to this instead.
     * @param condition The pathfinding stops when the condition is no longer valid.
     */
    fun GraphNode.pathFind(
        label: String,
        color: Color = LorenzColor.WHITE.toColor(),
        onFound: () -> Unit = {},
        allowRerouting: Boolean = false,
        onManualCancel: () -> Unit = {},
        condition: () -> Boolean,
    ) {
        if (isActive(position, label)) return
        resetNavigation()
        currentTargetNode = this
        IslandGraphs.allowRerouting = allowRerouting
        initNavigation(location = position, label, color, onFound, onManualCancel, condition)
    }

    /**
     * Activates pathfinding to a location on the current island.
     *
     * @param location The goal of the pathfinder.
     * @param label The name of the navigation goal in chat. Cannot be empty.
     * @param color The color of the lines in the world.
     * @param onFound The callback that gets fired when the goal is reached.
     * @param condition The pathfinding stops when the condition is no longer valid.
     */
    fun pathFind(
        location: LorenzVec,
        label: String,
        color: Color = LorenzColor.WHITE.toColor(),
        onFound: () -> Unit = {},
        onManualCancel: () -> Unit = {},
        condition: () -> Boolean,
    ) {
        if (isActive(location, label)) return
        require(label.isNotEmpty()) { "Label cannot be empty." }
        resetNavigation()
        allowRerouting = false
        initNavigation(location, label, color, onFound, onManualCancel, condition)
    }

    fun getGraph(): Graph = currentIslandGraph ?: error("current island graph is not loaded, state: $graphState")

    fun nodeOrNull(nodeName: String, nodeTag: GraphNodeTag): GraphNode? =
        getGraph().getClosestNode(nodeName, nodeTag)

    fun node(nodeName: String, nodeTag: GraphNodeTag): GraphNode =
        nodeOrNull(nodeName, nodeTag) ?: error("node not found: name: '$nodeName', tag: '$nodeTag'")

    fun nodes(nodeName: String, nodeTag: GraphNodeTag): List<GraphNode> =
        getGraph().getNodesWithNameAndTags(nodeName, nodeTag)

    fun nodesAround(node: GraphNode, condition: (GraphNode) -> Boolean): Set<GraphNode> =
        getGraph().nodesAround(node, condition)

    private fun initNavigation(
        location: LorenzVec,
        label: String,
        color: Color = LorenzColor.WHITE.toColor(),
        onFound: () -> Unit = {},
        onManualCancel: () -> Unit = {},
        condition: () -> Boolean,
    ) {
        currentTarget = location
        this.navigationLabel = label
        this.pathColor = color
        this.onFound = onFound
        this.onManualCancel = onManualCancel
        this.activeCondition = condition
        goal = getGraph().minByActive { it.position.distance(currentTarget!!) }
        updateNavigationProgress()
    }

    private fun updateNavigationProgress() {
        if (navigationLabel == "") return
        val distance = (pathRenderer?.remainingDistance ?: return).roundTo(1)

        if (distance == lastDisplayedDistance) return
        lastDisplayedDistance = distance
        if (distance == 0.0) return
        if (totalDistance == 0.0 || distance > totalDistance) {
            totalDistance = distance
        }

        val percentage = (1 - (distance / totalDistance)) * 100
        val component = "§e[SkyHanni] Navigating to §r$navigationLabel §f[§e$distance§f] §f(§c${percentage.roundTo(1)}%§f)".asComponent()
        component.onClick(onClick = ::manualCancel)
        component.hover = "§eClick to stop navigating!".asComponent()
        NavigationFeedback.sendPathFindMessage(component)
    }

    @HandleEvent
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (currentIslandGraph == null) return
        pathRenderer?.render(event)
    }

    fun isActive(testTarget: LorenzVec, testLabel: String): Boolean = testTarget == currentTarget && testLabel == navigationLabel

    fun findClosestNode(location: LorenzVec, condition: (GraphNode) -> Boolean, radius: Double = DEFAULT_NODE_SEARCH_RADIUS): GraphNode? {
        val found = getGraph().getNearestNode(location, condition)
        return found.takeIf { it.position.distance(location) < radius }
    }

    @HandleEvent
    private fun onCommandRegistration(event: CommandRegistrationEvent) {
        event.registerBrigadier("shreportlocation") {
            description = "Allows the user to report an error with pathfinding at the current location."
            category = CommandCategory.USERS_BUG_FIX
            argCallback("reason", BrigadierArguments.greedyString()) { reason ->
                sendReportLocation(
                    playerPosition,
                    reasonForReport = reason,
                    technicalInfo = "Manual reported graph location error via /shreportlocation",
                    "reason provided by user" to reason,
                )
            }
            simpleCallback {
                ChatUtils.userError("Usage: /shreportlocation <reason>")
                ChatUtils.chat(
                    "Give a reason that explains what's wrong at this location, e.g.: " +
                        "pathfinding goes through wall, ignores obvious shortcut, " +
                        "missing npc/fishing hotspot/skyblock area name in /shnavigate..",
                )
            }
        }
    }

    fun reportLocation(
        location: LorenzVec,
        userFacingReason: String,
        technicalInfo: String? = null,
        vararg extraData: Pair<String, Any?>,
    ) {
        sendReportLocation(
            location,
            reasonForReport = userFacingReason,
            technicalInfo = "Automatic graph location error: $technicalInfo",
            extraData = extraData,
        )
    }

    private fun sendReportLocation(
        location: LorenzVec,
        reasonForReport: String,
        technicalInfo: String? = null,
        vararg extraData: Pair<String, Any?>,
    ) {
        val graphArea = SkyBlockUtils.graphArea
        val scoreboardArea = SkyBlockUtils.scoreboardArea ?: "unknown"

        val data = mutableMapOf<String, Any?>()
        technicalInfo?.let {
            data["technical info"] = it
        }
        data.putAll(extraData.toMap())
        val island = SkyBlockUtils.currentIsland.name

        data["generic data"] = "below"
        data["island"] = island
        data["reported location"] = "/shtestwaypoint ${location.toLocalFormat()} pathfind"
        if (graphArea != scoreboardArea) {
            data["area graph"] = graphArea.orEmpty()
            data["area scoreboard"] = scoreboardArea
        }

        SkyHanniRepoManager.localRepoCommit.let { (sha, time) ->
            data["repo update time"] = time?.toString() ?: "none"
            data["repo update age"] = time?.passedSince() ?: "unknown"
            data["repo update hash"] = sha ?: "none"
        }

        ErrorManager.logErrorStateWithData(
            reasonForReport,
            "",
            noStackTrace = true,
            extraData = data.map { it.key to it.value }.normalizeAsArray(),
        )
    }
}
