package at.hannibal2.skyhanni.api.event

import at.hannibal2.skyhanni.utils.compat.DrawContextUtils
import net.minecraft.client.gui.GuiGraphicsExtractor

/**
 * Use @[HandleEvent]
 */
abstract class AbstractSkyHanniEvent protected constructor() {
    // TODO: This should only be accessible in the cancellable interface
    var isCancelled: Boolean = false
        private set

    interface Cancellable {
        fun cancel() {
            (this as AbstractSkyHanniEvent).isCancelled = true
        }
    }
}

abstract class SkyHanniEvent protected constructor() : AbstractSkyHanniEvent() {
    fun post() = prePost(onError = null)

    fun post(onError: (Throwable) -> Unit = {}) = prePost(onError)

    private fun prePost(onError: ((Throwable) -> Unit)?): SkyHanniEvent = apply {
        (this as? Rendering)?.let { DrawContextUtils.setContext(it.context) }
        SkyHanniEvents.getEventHandler(javaClass).post(this, onError)
        if (this is Rendering) DrawContextUtils.clearContext()
    }

    interface Rendering {
        val context: GuiGraphicsExtractor
    }

    typealias Cancellable = AbstractSkyHanniEvent.Cancellable
}

abstract class AsyncSkyHanniEvent protected constructor() : AbstractSkyHanniEvent() {
    suspend fun post() = AsyncEventDispatchTracker.dispatch {
        SkyHanniEvents.getAsyncEventHandler(javaClass).post(this, onError = null)
    }

    suspend fun post(onError: (Throwable) -> Unit = {}) = AsyncEventDispatchTracker.dispatch {
        SkyHanniEvents.getAsyncEventHandler(javaClass).post(this, onError)
    }
}

abstract class CancellableSkyHanniEvent : SkyHanniEvent(), AbstractSkyHanniEvent.Cancellable

abstract class GenericSkyHanniEvent<T>(val type: Class<T>) : CancellableSkyHanniEvent()

abstract class RenderingSkyHanniEvent(
    override val context: GuiGraphicsExtractor,
) : SkyHanniEvent(), SkyHanniEvent.Rendering
