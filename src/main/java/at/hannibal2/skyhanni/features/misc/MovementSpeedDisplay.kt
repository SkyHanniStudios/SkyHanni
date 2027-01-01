package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.minecraftevents.ClientEvents
import at.hannibal2.skyhanni.config.enums.OutsideSBFeature
import at.hannibal2.skyhanni.events.GuiRenderEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NumberUtil.roundTo
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.client.player.LocalPlayer
import kotlin.math.roundToInt

@SkyHanniModule
object MovementSpeedDisplay {

    private val config get() = SkyHanniMod.feature.misc

    /**
     * This speed value represents the movement speed in blocks per second.
     * This has nothing to do with the speed stat.
     */
    val bpsMoveSpeed get() = blocksPerTick * (TpsCounter.rawTps?.roundToInt()?.takeIf { it > 0 } ?: 20)

    var blocksPerTick = 0.0
        get() = if (ClientEvents.totalTicks - lastMoveTick <= 1) field else 0.0
        private set
    private var lastMoveTick = 0

    @HandleEvent
    private fun onEntityMove(event: EntityMoveEvent<LocalPlayer>) {
        val now = ClientEvents.totalTicks
        if (now - lastMoveTick > 1 || now % 5 == 0) blocksPerTick = event.distance
        lastMoveTick = now
    }

    @HandleEvent
    fun onGuiRenderOverlay(event: GuiRenderEvent.GuiOverlayRenderEvent) {
        if (!isEnabled()) return

        val display = Renderable.text("Movement Speed: ${bpsMoveSpeed.roundTo(2)}")
        config.playerMovementSpeedPos.renderRenderable(display, posLabel = "Movement Speed")
    }

    fun sbEnabled() = SkyBlockUtils.inSkyBlock || OutsideSBFeature.MOVEMENT_SPEED.isSelected()
    fun isEnabled() = SkyBlockUtils.onHypixel && sbEnabled() && config.playerMovementSpeed
}
