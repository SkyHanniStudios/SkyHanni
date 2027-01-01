package at.hannibal2.skyhanni.events.item

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.NeuInternalName

/**
 * All shard events, including fusions, syphoning, and sending to Hunting Box.
 */
open class ShardEvent(
    val shardInternalName: NeuInternalName,
    val amount: Int,
    val source: ShardSource,
) : SkyHanniEvent()

/**
 * Shard events that are explicitly the player gaining shards, for profit trackers and such.
 */
class ShardGainEvent(
    shardInternalName: NeuInternalName,
    amount: Int,
    source: ShardSource,
) : ShardEvent(shardInternalName, amount, source)

/** Fired after the stored amounts or the repo data of the attribute shards changed. */
@PrimaryFunction("onAttributeShardUpdate")
object AttributeShardUpdateEvent : SkyHanniEvent()

enum class ShardSource {
    SYPHON,
    FUSE,
    CHARM,
    HUNT,
    FISHING,
    SENT_TO_HUNTING_BOX,
    CAPTURED,
    FLOOR_DROP,
    GIVEN,
    BOSS,
}
