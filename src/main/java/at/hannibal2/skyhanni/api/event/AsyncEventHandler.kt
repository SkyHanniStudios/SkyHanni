package at.hannibal2.skyhanni.api.event

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.EventListeners.Listener
import at.hannibal2.skyhanni.test.command.ErrorManager
import at.hannibal2.skyhanni.test.command.ErrorManager.maybeSkipError
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.compat.componentBuilder
import at.hannibal2.skyhanni.utils.compat.withColor
import at.hannibal2.skyhanni.utils.system.PlatformUtils
import net.minecraft.ChatFormatting
import kotlin.coroutines.cancellation.CancellationException

class AsyncEventHandler<T : AsyncSkyHanniEvent> private constructor(
    val name: String,
    private val listeners: List<Listener>,
) {
    val invokeLog = SkyHanniEvents.EventInvokeLog()

    constructor(event: Class<T>, listeners: List<Listener>) : this(
        (event.name.split(".").lastOrNull() ?: event.name).replace("$", "."),
        listeners,
    ) {
        if (PlatformUtils.isDevEnvironment) {
            listeners.forEach { listener ->
                check(!listener.receiveCancelled) {
                    "Asynchronous listener cannot be cancelled: ${listener.name} at $name"
                }
                check(listener.indices.size == ListenerCollection.BUCKET_COUNT) {
                    "Asynchronous listener cannot be island specific: ${listener.name} at $name"
                }
                checkNotNull(listener.suspendInvoker) {
                    "Asynchronous listener must be suspendable: ${listener.name} at $name"
                }
            }
        }
    }

    suspend fun post(event: T, onError: ((Throwable) -> Unit)? = null): Boolean {
        invokeLog.invokeCount++
        if (SkyHanniEvents.isDisabledHandler(name)) return false

        var errors = 0
        listeners.forEach { listener ->
            if (!listener.shouldInvoke(event)) return@forEach

            try {
                @Suppress("UnsafeCallOnNullableType")
                listener.suspendInvoker!!(event)
            } catch (e: CancellationException) {
                throw e
            } catch (originalThrowable: Throwable) {
                val throwable = originalThrowable.maybeSkipError()
                errors++
                if (errors <= 3) {
                    val errorName = throwable::class.simpleName ?: "error"
                    val message = "Caught ${StringUtils.optionalAn(errorName)} $errorName in " +
                        "${listener.name} at $name: ${throwable.message}"
                    val _ = runCatching {
                        ErrorManager.logErrorWithData(throwable, message, ignoreErrorCache = onError != null)
                    }
                }
                onError?.invoke(throwable)
            }
        }

        if (errors > 3) {
            ChatUtils.chat(
                componentBuilder {
                    append("[SkyHanni/${SkyHanniMod.VERSION}] ${errors - 3} more errors in $name are hidden!")
                    withColor(ChatFormatting.RED)
                },
            )
        }
        return event.isCancelled
    }
}
