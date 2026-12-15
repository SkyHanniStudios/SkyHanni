package at.hannibal2.skyhanni.events.garden.farming

import at.hannibal2.skyhanni.data.InteractClick
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.features.garden.CropType
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction

/**
 * When the player clicks on a block that is linked to a CropType while in the garden.
 */
@PrimaryFunction("onCropClick")
class CropClickEvent<C : InteractClick.Type>(
    blockClickEvent: BlockClickEvent<C>,
    val crop: CropType,
) : BlockClickEvent<C>(blockClickEvent.virtual, blockClickEvent.position, blockClickEvent.itemInHand)
