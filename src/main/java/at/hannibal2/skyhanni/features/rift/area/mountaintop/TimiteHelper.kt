package at.hannibal2.skyhanni.features.rift.area.mountaintop

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.ServerBlockChangeEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.minecraft.ChunkLoadEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.BlockUtils.getBlockStateAt
import at.hannibal2.skyhanni.utils.ConditionalUtils
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat
import at.hannibal2.skyhanni.utils.compat.ColoredBlockCompat.Companion.isStainedGlassPane
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawDynamicText
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object TimiteHelper {

    private val config get() = SkyHanniMod.feature.rift.area.mountaintop.timite
    private val TIME_GUN = "TIME_GUN".toInternalName()

    // TODO reform to data class, use Resettable
    private var holdingClick = SimpleTimeMark.farPast()
    private var lastClick = SimpleTimeMark.farPast()
    private var currentPos: LorenzVec? = null
    private var currentBlockState: BlockState? = null
    private var doubleTimeShooting = false

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onBlockHit(event: BlockClickEvent) {
        if (!isEnabled() || !config.evolutionTimer) return
        if (InventoryUtils.itemInHandId != TIME_GUN) return
        if (event.clickType != InteractClickType.RIGHT_CLICK) return
        if (event.position != currentPos || currentBlockState != event.blockState) {
            lastClick = SimpleTimeMark.farPast()

            if (event.position == currentPos && currentBlockState != event.blockState) {
                if (!event.blockState.isMined()) locations[event.position] = SimpleTimeMark.now()
                doubleTimeShooting = true
            } else {
                doubleTimeShooting = false
            }
        }
        currentPos = event.position
        currentBlockState = event.blockState

        val blockState = event.blockState
        if (!blockState.isStainedGlassPane(ColoredBlockCompat.BLUE) && !blockState.isStainedGlassPane(ColoredBlockCompat.LIGHT_BLUE)) return

        if (lastClick + 300.milliseconds > SimpleTimeMark.now()) {
            lastClick = SimpleTimeMark.now()
            return
        }
        lastClick = SimpleTimeMark.now()
        holdingClick = SimpleTimeMark.now()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onGuiRender(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!isEnabled() || !config.evolutionTimer) return
        if (InventoryUtils.itemInHandId != TIME_GUN) return
        if (lastClick + 400.milliseconds < SimpleTimeMark.now()) {
            holdingClick = SimpleTimeMark.farPast()
            doubleTimeShooting = false
        }
        if (holdingClick.isFarPast()) return

        if (currentBlockState?.isStainedGlassPane() != true) return

        val time = if (doubleTimeShooting) 1800 else 2000
        val timeLeft = holdingClick + time.milliseconds
        if (!timeLeft.isInPast()) {
            val formattedTime = timeLeft.timeUntil().format(showMilliSeconds = true)
            config.timerPosition.renderRenderable(
                Renderable.text("§b$formattedTime"),
                posLabel = "Timite Helper",
            )
        }
    }

    private val timitePanes = mutableSetOf<LorenzVec>()
    private val locations = mutableMapOf<LorenzVec, SimpleTimeMark>()

    private fun BlockState.isTimite() = isStainedGlassPane(ColoredBlockCompat.BLUE)
    private fun BlockState.isMined() = block == Blocks.AIR || isStainedGlassPane(ColoredBlockCompat.LIGHT_BLUE)

    @HandleEvent
    private fun onConfigLoad() = ConditionalUtils.onToggle(config.enabled, config.expiryTimer, observer = ::trackNearbyPanes)

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onPlayerMove(event: EntityMoveEvent<LocalPlayer>) = trackNearbyPanes()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onScoreboardAreaChange() = trackNearbyPanes()

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onChunkLoad(event: ChunkLoadEvent) {
        timitePanes.removeIf { !it.getBlockStateAt().isTimite() }
        timitePanes += event.findBlocks { it.isTimite() }
        locations.keys.removeIf { it.getBlockStateAt().isMined() }
        trackNearbyPanes()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onServerBlockChange(event: ServerBlockChangeEvent) {
        DelayedRun.runNextTickEnd { updatePane(event.location) }
    }

    private fun updatePane(location: LorenzVec) {
        val state = location.getBlockStateAt()
        if (state.isTimite()) timitePanes += location else timitePanes -= location
        if (state.isMined()) locations -= location
        trackNearbyPanes()
    }

    private fun trackNearbyPanes() {
        if (!isEnabled() || !config.expiryTimer.get()) return
        for (pane in timitePanes) {
            if (pane !in locations && pane.distanceToPlayer() <= 15) locations[pane] = SimpleTimeMark.now()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled() || !config.expiryTimer.get()) return

        for (location in locations.entries) {
            val timeLeft = location.value + 31.seconds
            if (timeLeft.timeUntil() < 6.seconds) {
                event.drawDynamicText(location.key, "§c${timeLeft.timeUntil().format()}", 1.5)
            }
        }
    }

    @HandleEvent
    fun onWorldChange() {
        timitePanes.clear()
        locations.clear()
    }

    private fun isEnabled() = RiftApi.inMountainTop() && config.enabled.get()
}
