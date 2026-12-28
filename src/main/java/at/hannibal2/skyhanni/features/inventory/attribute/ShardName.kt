package at.hannibal2.skyhanni.features.inventory.attribute

import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName

@JvmInline
value class ShardName private constructor(private val value: String) {
    val bazaarKey: String get() = "SHARD_$value"

    fun toBazaarName(): NeuInternalName = bazaarKey.toInternalName()

    companion object {
        fun fromName(name: String): ShardName = ShardName(name.uppercase().replace(" ", "_"))

        fun fromBazaarName(name: NeuInternalName): ShardName? =
            if (name.startsWith("SHARD_")) ShardName(name.asString().removePrefix("SHARD_")) else null
    }
}
