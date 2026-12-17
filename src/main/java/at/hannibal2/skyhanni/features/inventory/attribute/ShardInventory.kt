package at.hannibal2.skyhanni.features.inventory.attribute

import at.hannibal2.skyhanni.utils.NeuInternalName
import java.util.concurrent.atomic.AtomicReference

internal class ShardInventory {
    private val pending = AtomicReference<Set<NeuInternalName>?>()
    private var current = emptySet<NeuInternalName>()

    fun submit(shards: Set<NeuInternalName>) = pending.set(shards)

    fun poll(): Boolean {
        current = pending.getAndSet(null) ?: return false
        return true
    }

    fun filter(onlyCurrentInventory: Boolean): Set<NeuInternalName>? = current.takeIf { onlyCurrentInventory }
}
