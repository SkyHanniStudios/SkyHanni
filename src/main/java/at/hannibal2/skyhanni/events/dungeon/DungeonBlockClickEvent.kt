package at.hannibal2.skyhanni.events.dungeon

import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.events.BlockClickEvent

class DungeonBlockClickEvent<C : InteractClickType>(
    val blockType: DungeonBlockType,
    blockClickEvent: BlockClickEvent<C>,
) : BlockClickEvent<C>(blockClickEvent.virtual, blockClickEvent.position, blockClickEvent.itemInHand)

enum class DungeonBlockType {
    LEVER,
    CHEST,
    TRAPPED_CHEST,
    WITHER_ESSENCE,
}
