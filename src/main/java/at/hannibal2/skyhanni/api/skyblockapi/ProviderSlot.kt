package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.skyblockapi.DataSource.Companion.resolve
import at.hannibal2.skyhanni.utils.VirtualEnumEntry
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.enumMapOf

/**
 * The providers of the domain D by source, as the companion of that domain's provider class. Providers join on creation.
 */
abstract class ProviderSlot<D : DataDomainType, C, P : DomainDataProvider<D, C, *>> where C : Enum<C>, C : DomainCapability<D> {

    val domain: DataDomain = DataDomainType.entryOf(this, ProviderSlot::class.java.typeParameters[0])

    private val providers = enumMapOf<DataSource, P>()

    init {
        DataSource.register(this)
    }

    fun register(provider: P) {
        providers[provider.source] = provider
    }

    fun providing(capability: C): P = domain.resolve().let { source ->
        providers[source]?.takeIf { capability in it.capabilities } ?: providers.getValue(source.other)
    }

    inline fun <reified V : VirtualEnumEntry<C>> providing(): P = providing(VirtualEnumEntry.entryOf<C, V>())

    fun mismatches(): List<String> {
        val ours = providers[DataSource.SKYHANNI] ?: return emptyList()
        val theirs = providers[DataSource.SKYBLOCK_API] ?: return emptyList()
        return ours.capabilities.intersect(theirs.capabilities).mapNotNull { capability ->
            val own = with(ours) { capability.read() }
            val library = with(theirs) { capability.read() }
            "$capability: ${ours.source}=$own, ${theirs.source}=$library".takeIf { own != library }
        }
    }
}
