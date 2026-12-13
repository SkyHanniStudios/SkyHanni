package at.hannibal2.skyhanni.utils.renderables.animated

import at.hannibal2.skyhanni.utils.FakePlayer
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.inPartialSeconds
import at.hannibal2.skyhanni.utils.renderables.FakePlayerRenderable
import at.hannibal2.skyhanni.utils.renderables.FakePlayerRenderableConfig
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.animated.framed.EquipmentSlotAnimationState
import net.minecraft.world.entity.EquipmentSlot
import kotlin.time.Duration

/**
 * Draws a [FakePlayer] and advances per-slot [EquipmentSlotAnimationState]s every frame,
 * pushing the correct [net.minecraft.world.item.ItemStack] onto the entity before each draw.
 *
 * Obtain instances via [Renderable.Companion.animatedFakePlayer].
 */
class AnimatedFakePlayerRenderable private constructor(
    player: FakePlayer,
    override val config: AnimatedFakePlayerRenderableConfig,
) : FakePlayerRenderable(player, config), TimeDependentRenderable {

    override var lastRenderTime: SimpleTimeMark = SimpleTimeMark.now()

    override fun renderWithDelta(mouseOffsetX: Int, mouseOffsetY: Int, deltaTime: Duration) {
        for ((slot, state) in config.animatedSlots) {
            state.advance(deltaTime.inPartialSeconds)
            player.equipment.set(slot, state.currentStack)
        }
        drawPlayer(mouseOffsetX, mouseOffsetY)
    }

    @Suppress("DEPRECATION")
    @Deprecated("Use renderWithDelta instead", ReplaceWith("renderWithDelta(mouseOffsetX, mouseOffsetY, deltaTime)"))
    override fun render(mouseOffsetX: Int, mouseOffsetY: Int) =
        super<TimeDependentRenderable>.render(mouseOffsetX, mouseOffsetY)

    companion object {
        /**
         * Slots absent from the map are expected to already be set on [player] and will not be touched per frame.
         * Passing an empty map produces behavior identical to [at.hannibal2.skyhanni.utils.renderables.fakePlayer].
         */
        fun Renderable.Companion.animatedFakePlayer(
            player: FakePlayer,
            config: AnimatedFakePlayerRenderableConfig.() -> Unit = {},
        ) = AnimatedFakePlayerRenderable(player, AnimatedFakePlayerRenderableConfig().apply(config))
    }
}

/**
 * Animated fake player renderable config
 * @property animatedSlots maps each equipment slot carrying animated frames to its [EquipmentSlotAnimationState].
 */
class AnimatedFakePlayerRenderableConfig : FakePlayerRenderableConfig() {
    var animatedSlots: Map<EquipmentSlot, EquipmentSlotAnimationState> = emptyMap()
}
