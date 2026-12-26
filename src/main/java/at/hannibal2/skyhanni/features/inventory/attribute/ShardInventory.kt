package at.hannibal2.skyhanni.features.inventory.attribute

import at.hannibal2.skyhanni.utils.NeuInternalName

internal class ShardInventory {
    private var pending: Set<NeuInternalName>? = null
    private var current = emptySet<NeuInternalName>()

    fun submit(shards: Set<NeuInternalName>) {
        pending = shards
    }

    fun poll(): Boolean {
        current = pending ?: return false
        pending = null
        return true
    }

    fun filter(onlyCurrentInventory: Boolean): Set<NeuInternalName>? = current.takeIf { onlyCurrentInventory }
}
