package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.skyblockapi.DataSources.isActive
import at.hannibal2.skyhanni.api.skyblockapi.DataSources.resolve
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
 * Holds both providers of a domain. Facades read through active, or through providing for a one-sided value.
 */
class ProviderSlot<C : Enum<C>, P : DataProvider<C>>(val domain: DataDomain, private val skyHanni: P, private val library: P) {

    val active: P get() = of(domain.resolve())

    inline fun <reified E : DataSource> isActive(): Boolean = domain.isActive(E::class.java.newInstance())

    fun providing(capability: C): P = active.let { provider ->
        if (capability in provider.capabilities) provider else of(provider.source.other)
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
