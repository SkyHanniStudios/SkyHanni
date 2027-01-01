package at.hannibal2.skyhanni.features.rift.area.dreadfarm

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.IslandGraphs
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.jsonobjects.repo.RiftWoodenButtonsJson
import at.hannibal2.skyhanni.data.model.graph.GraphNode
import at.hannibal2.skyhanni.data.model.graph.GraphNodeTag
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.events.ItemClickEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.ServerBlockChangeEvent
import at.hannibal2.skyhanni.events.chat.SkyHanniChatEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.features.rift.RiftApi.isBlowgun
import at.hannibal2.skyhanni.features.rift.everywhere.EnigmaSoulWaypoints.soulLocations
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockAt
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockStateAt
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.LocationUtils.canBeSeen
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawWaypointFilled
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.ButtonBlock
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object WoodenButtonsHelper {

    private val config get() = RiftApi.config.enigmaSoulWaypoints

    private val patternGroup = RepoPattern.group("rift.area.dreadfarm.buttons")

    /**
     * REGEX-TEST: §eYou have hit §r§b1/56 §r§eof the wooden buttons!
     * REGEX-TEST: §eYou have hit §r§b10/56 §r§eof the wooden buttons!
     */
    private val buttonHitPattern by patternGroup.pattern(
        "hit",
        "§eYou have hit §r§b\\d+/56 §r§eof the wooden buttons!",
    )

    private var buttonLocations = emptyMap<String, List<LorenzVec>>()
    private val hitButtons = mutableSetOf<LorenzVec>()
    private var lastHitButton: LorenzVec? = null
    private var currentSpot: GraphNode? = null
    private var lastBlowgunFire = SimpleTimeMark.farPast()
    private val poweredButtons = mutableSetOf<LorenzVec>()

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<RiftWoodenButtonsJson>("rift/RiftWoodenButtons")
        buttonLocations = mutableMapOf<String, List<LorenzVec>>().apply {
            data.houses.forEach { [houseName, spots] ->
                spots.forEach { spot ->
                    this["$houseName House:${spot.position}"] = spot.buttons
                }
            }
        }
        DelayedRun.runNextTick(::findClosestSpot)
    }

    @HandleEvent
    fun onWorldChange() {
        hitButtons.clear()
        poweredButtons.clear()
        RiftApi.allButtonsHit = false
        currentSpot = null
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onPlayerEyeMove() {
        if (poweredButtons.isNotEmpty()) checkPoweredButtons()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onClosestGraphNodeChange() = findClosestSpot()

    @HandleEvent
    private fun onConfigLoad() = config.showButtonsHelper.onToggle(::findClosestSpot)

    fun findClosestSpot() {
        if (!showButtons()) return
        val graph = IslandGraphs.currentIslandGraph ?: return

        val closestNode = graph.getNearestNode { node ->
            node.hasTag(GraphNodeTag.RIFT_BUTTONS_QUEST) &&
                buttonLocations["${node.name}:${node.position}"]?.any { !hitButtons.contains(it) } == true
        }

        if (closestNode != currentSpot) {
            currentSpot = closestNode
            currentSpot?.let {
                IslandGraphs.pathFind(
                    it.position,
                    "Button Spot",
                    config.color.toColor(),
                    condition = { config.showPathFinder && config.showButtonsHelper.get() },
                )
            }
        }
    }

    @HandleEvent
    fun onBlockClick(event: BlockClickEvent) {
        if (!checkButtons()) return

        val location = event.position
        val oakButtonBlock = Blocks.OAK_BUTTON
        if (location.getBlockAt() == oakButtonBlock && !hitButtons.contains(location)) {
            lastHitButton = event.position
        }
    }

    @HandleEvent
    fun onItemClick(event: ItemClickEvent) {
        if (!checkButtons()) return
        if (event.clickType != InteractClickType.RIGHT_CLICK) return
        if (!event.itemInHand.isBlowgun) return
        lastBlowgunFire = SimpleTimeMark.now()
        poweredButtons += buttonLocations.values.flatten().filter { it.isPoweredButton() }
        checkPoweredButtons()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onServerBlockChange(event: ServerBlockChangeEvent) {
        if (lastBlowgunFire.passedSince() > 2.5.seconds) return
        DelayedRun.runNextTickEnd {
            val location = event.location
            if (location.isPoweredButton() && buttonLocations.values.any { location in it }) poweredButtons += location
            checkPoweredButtons()
        }
    }

    private fun LorenzVec.isPoweredButton(): Boolean {
        val blockState = getBlockStateAt()
        return blockState.block is ButtonBlock && blockState.getValue(ButtonBlock.POWERED)
    }

    private fun checkPoweredButtons() {
        if (lastBlowgunFire.passedSince() > 2.5.seconds) return poweredButtons.clear()
        poweredButtons.removeIf { !it.isPoweredButton() }
        for (button in poweredButtons.filter { it.canBeSeen(1..3) }) {
            poweredButtons -= button
            if (button == lastHitButton || button in hitButtons) continue
            lastHitButton = button
            addLastHitButton()
        }
    }

    private fun addLastHitButton() {
        if (lastHitButton !in hitButtons) {
            lastHitButton?.let { hitButtons.add(it) }
            findClosestSpot()
        }
    }

    @HandleEvent
    fun onChat(event: SkyHanniChatEvent.Allow) {
        if (!checkButtons()) return

        buttonHitPattern.matchMatcher(event.message) {
            addLastHitButton()
        }

        if (event.message != "§eYou've hit all §r§b56 §r§ewooden buttons!") return
        RiftApi.allButtonsHit = true
        hitButtons.clear()
        buttonLocations.values.flatten().let(hitButtons::addAll)
        soulLocations["Dreadfarm"]?.get("Buttons")?.let {
            IslandGraphs.pathFind(
                it,
                "Buttons Enigma Soul",
                config.color.toColor(),
                condition = { config.showPathFinder },
            )
        }
    }

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!showButtons()) return

        val spot = currentSpot ?: return
        val distance = spot.position.distanceToPlayer()
        if (distance > 2.5) {
            event.drawDynamicText(spot.position.add(y = 1), "Hit Buttons Here!", 1.25)
        }

        if (distance > 15.0) return
        val spotName = "${spot.name}:${spot.position}"
        buttonLocations[spotName]?.forEach { button ->
            if (!hitButtons.contains(button)) {
                event.drawWaypointFilled(button, config.color.toColor(), inverseAlphaScale = true)
            }
        }
    }

    private fun checkButtons() = RiftApi.inRift() && !RiftApi.allButtonsHit
    fun showButtons() = checkButtons() && RiftApi.trackingButtons && config.showButtonsHelper.get()
}
