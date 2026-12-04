package at.hannibal2.skyhanni.events.entity.generic

import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.events.WorldClickEvent
import at.hannibal2.skyhanni.skyhannimodule.PrimaryFunction
import at.hannibal2.skyhanni.utils.SafeItemStack
import net.minecraft.world.entity.Entity

/**
 * Fired when the player clicks on an entity in the world.
 *
 * @param clickType The type of click (left or right).
 * @param action The interaction action performed on the entity.
 * @param entity The entity that was clicked.
 * @param itemInHand The item held by the player at the time of the click, or null if empty.
 */
@PrimaryFunction("onEntityClick")
class EntityClickEvent<C : InteractClickType>(
    clickType: C,
    val action: ActionType,
    val entity: Entity,
    itemInHand: SafeItemStack?,
) : WorldClickEvent<C>(clickType, itemInHand) {

    enum class ActionType {
        INTERACT,
        ATTACK,
        INTERACT_AT,
    }
}
