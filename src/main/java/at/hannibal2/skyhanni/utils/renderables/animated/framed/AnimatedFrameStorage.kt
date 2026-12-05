package at.hannibal2.skyhanni.utils.renderables.animated.framed

import at.hannibal2.skyhanni.utils.NeuItemStackProvider
import at.hannibal2.skyhanni.utils.SafeItemStack
import io.github.notenoughupdates.moulconfig.observer.Property

sealed interface AnimatedFrameStorage<T : AnimatedFrame> {
    val frames: List<T>
    val tickRateProvider: FrameTickRateProvider
    var currentFrameIndex: Int
}

open class AnimatedFrameLocalStorage<T : AnimatedFrame>(
    override val frames: List<T>,
    override val tickRateProvider: FrameTickRateProvider = FrameTickRateProvider.of(1.0),
) : AnimatedFrameStorage<T> {
    override var currentFrameIndex: Int = 0
}

sealed interface AnimatedFrame {
    val transitionTicks: Int
}

/**
 * A class that defines behavior for a 'frame' of an SafeItemStack animation.
 *
 * A ticks parameter of 0 will make the frame last permanently.
 *
 * @param stack The SafeItemStack that should render during this frame.
 * @param transitionTicks How long this frame should last, in ticks (assuming a nominal 20/s)
 */
class ItemStackAnimatedFrame(
    private val stackProvider: () -> SafeItemStack,
    override val transitionTicks: Int = 0,
) : AnimatedFrame {
    constructor(itemStack: SafeItemStack, ticks: Int = 0) : this({ itemStack }, ticks)
    constructor(provider: NeuItemStackProvider, ticks: Int = 0) : this(provider::stack, ticks)

    val stack: SafeItemStack get() = stackProvider()
}

class FrameTickRateProvider private constructor(
    private val provider: (AnimatedFrame) -> Int = { it.transitionTicks },
) {
    companion object {
        fun <E : Number> of(value: E) = FrameTickRateProvider { value.toInt() }
        fun <E : Number> of(property: Property<E>) = FrameTickRateProvider { property.get().toInt() }

        /** Uses each frame's own [AnimatedFrame.transitionTicks] as the tick rate. */
        fun perFrame() = FrameTickRateProvider { it.transitionTicks }
        fun ofFrame() = FrameTickRateProvider()
    }

    fun getTransitionTicks(frame: AnimatedFrame): Int = provider(frame)
}
