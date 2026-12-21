package at.hannibal2.skyhanni.events.entity

import at.hannibal2.skyhanni.api.event.SkyHanniEvent
import at.hannibal2.skyhanni.data.entity.EntityGroup

/**
 * Base of the entity group events. Posted on the main thread by entity group detection.
 */
sealed class EntityGroupEvent(val group: EntityGroup) : SkyHanniEvent() {

    /**
     * Fired when a pet, deployable or preview NPC group is detected with the parts present at that moment.
     */
    class Spawn(group: EntityGroup) : EntityGroupEvent(group)

    /**
     * Fired when a detected group gains a late part or its name stand. The group object stays the same.
     */
    class Update(group: EntityGroup) : EntityGroupEvent(group)

    /**
     * Fired when the lead entity of a detected group is gone, and on a detection reset.
     */
    class DeSpawn(group: EntityGroup) : EntityGroupEvent(group)
}
