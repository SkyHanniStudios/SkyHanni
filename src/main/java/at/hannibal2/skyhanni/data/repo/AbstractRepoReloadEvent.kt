package at.hannibal2.skyhanni.data.repo

import at.hannibal2.skyhanni.api.event.AbstractSkyHanniEvent
import kotlinx.coroutines.runBlocking

abstract class AbstractRepoReloadEvent(open val manager: AbstractRepoManager<*>) : AbstractSkyHanniEvent() {
    suspend inline fun <reified T : Any> getConstant(constant: String): T = runCatching {
        // This will throw an error if the constant is not found
        manager.getRepoDataAsync<T>("constants", constant).also {
            // So we can safely assume it exists and is successfully loaded
            manager.addSuccessfulConstant(constant)
        }
    }.getOrElse {
        // Will log and re-throw the error
        manager.addUnsuccessfulConstant(constant, it)
    }
}
