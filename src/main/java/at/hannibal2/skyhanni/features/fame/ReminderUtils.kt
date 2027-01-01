package at.hannibal2.skyhanni.features.fame

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandTypeTag
import at.hannibal2.skyhanni.events.dungeon.DungeonCompleteEvent
import at.hannibal2.skyhanni.events.skyblock.BusyEndEvent
import at.hannibal2.skyhanni.features.dungeon.DungeonApi
import at.hannibal2.skyhanni.features.garden.contest.FarmingContestApi
import at.hannibal2.skyhanni.features.nether.kuudra.KuudraApi
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule

@SkyHanniModule
object ReminderUtils {

    private var wasBusy = false

    fun updateBusy() {
        val busy = isBusy()
        if (wasBusy && !busy) BusyEndEvent.post()
        wasBusy = busy
    }

    @HandleEvent
    private fun onIslandJoin() = updateBusy()

    @HandleEvent
    private fun onIslandLeave() = updateBusy()

    @HandleEvent
    private fun onKuudraEnter() = updateBusy()

    @HandleEvent
    private fun onDungeonComplete(event: DungeonCompleteEvent) = updateBusy()

    /**
     * TODO:
     *  add arachne fight
     *  add slayer boss spawned
     *  add dragon fight
     *  add experimentation solver
     *  add matriach lair
     *  add server restart
     */
    fun isBusy(ignoreFarmingContest: Boolean = false): Boolean =
        (DungeonApi.inDungeon() && !DungeonApi.completed) ||
            KuudraApi.inKuudra ||
            (FarmingContestApi.inContest && !ignoreFarmingContest) ||
            RiftApi.inRift() ||
            IslandTypeTag.BUSY.isInIsland()
}
