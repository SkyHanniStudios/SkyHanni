package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.test.command.ErrorManager

/**
 * One implementation of a data domain. C lists every value of the domain, capabilities the ones answered here.
 */
interface DataProvider<C : Enum<C>> {
    val source: DataSource
    val capabilities: Set<C>

    fun read(capability: C): Any?

    fun unsupported(capability: C): Nothing = ErrorManager.skyHanniError(
        "Data provider was asked for a value it does not support",
        "source" to source,
        "capability" to capability,
    )
}

/**
 * Base for providers whose backend has no change events. Watched values are polled while the provider is active.
 */
abstract class DiffingProvider {

    private val watches = mutableListOf<Watch<*>>()

    protected fun <T> watch(read: () -> T, onChange: (T) -> Unit) {
        watches.add(Watch(read, onChange))
    }

    fun poll() = watches.forEach { it.poll() }

    fun resync() = watches.forEach { it.resync() }

    private class Watch<T>(private val read: () -> T, private val onChange: (T) -> Unit) {
        private var synced = false
        private var last: T? = null

        fun resync() {
            last = read()
            synced = true
        }

        fun poll() {
            if (!synced) return resync()
            val now = read()
            if (now == last) return
            last = now
            onChange(now)
        }
    }
}

/**
 * Holds both providers of a domain. Facades read through active, or through providing for a one-sided value.
 */
class ProviderSlot<C : Enum<C>, P : DataProvider<C>>(val domain: DataDomain, private val skyHanni: P, private val library: P) {

    private var lastSource: DataSource? = null

    val active: P get() = of(DataSources.resolve(domain))

    fun isActive(source: DataSource): Boolean = DataSources.resolve(domain) == source

    fun providing(capability: C): P = active.let { provider ->
        if (capability in provider.capabilities) provider else of(provider.source.other)
    }

    fun tick() {
        val provider = active
        val switched = lastSource != provider.source
        lastSource = provider.source
        val diffing = provider as? DiffingProvider ?: return
        if (switched) diffing.resync() else diffing.poll()
    }

    fun mismatches(): List<String> = skyHanni.capabilities.intersect(library.capabilities).mapNotNull { capability ->
        val ours = skyHanni.read(capability)
        val theirs = library.read(capability)
        "$capability: ${skyHanni.source}=$ours, ${library.source}=$theirs".takeIf { ours != theirs }
    }

    private fun of(source: DataSource): P = when (source) {
        DataSource.SKYHANNI -> skyHanni
        DataSource.SKYBLOCK_API -> library
    }
}
