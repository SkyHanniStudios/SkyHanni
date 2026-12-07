package at.hannibal2.skyhanni.api.skyblockapi

import at.hannibal2.skyhanni.api.skyblockapi.DataSource.Companion.pick
import at.hannibal2.skyhanni.utils.VirtualEnumEntry
import net.minecraft.data.DataProvider

/**
 * Holds both providers of the domain D. Facades read each value through providing, naming its capability.
 */
class ProviderSlot<D : DataDomainType, C, P : DomainDataProvider<D, C>> @PublishedApi internal constructor(
    val domain: DataDomain,
    private val skyHanni: P,
    private val library: P,
) where C : Enum<C>, C : DomainCapability<D> {

    fun providing(capability: C): P = domain.pick(skyHanni, library).takeIf {
        capability in it.capabilities
    } ?: domain.pick(library, skyHanni)

    inline fun <reified V : VirtualEnumEntry<C>> providing(): P = providing(VirtualEnumEntry.entryOf<C, V>())

    fun mismatches(): List<String> = skyHanni.capabilities.intersect(library.capabilities).mapNotNull { capability ->
        val ours = with(skyHanni) { capability.read() }
        val theirs = with(library) { capability.read() }
        "$capability: ${DataSource.SKYHANNI}=$ours, ${DataSource.SKYBLOCK_API}=$theirs".takeIf { ours != theirs }
    }

    companion object {
        inline operator fun <reified D : DataDomainType, C, P : DomainDataProvider<D, C>> invoke(
            skyHanni: P,
            library: P,
        ): ProviderSlot<D, C, P> where C : Enum<C>, C : DomainCapability<D> =
            DataSource.register(ProviderSlot(DataDomainType.entryOf<D>(), skyHanni, library))
    }
}
