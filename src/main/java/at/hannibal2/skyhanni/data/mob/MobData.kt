package at.hannibal2.skyhanni.data.mob

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.SkyHanniLogger
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfAllNotNull
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object MobData {

    class MobSet : HashSet<Mob>()

    val players = MobSet()
    val displayNpcs = MobSet()
    val skyblockMobs = MobSet()
    val summoningMobs = MobSet()
    val special = MobSet()
    val currentMobs = MobSet()

    val entityToMob = mutableMapOf<LivingEntity, Mob>()

    internal val notSeenMobs = MobSet()

    const val ENTITY_RENDER_RANGE_IN_BLOCKS = 80.0 // Entity DeRender after ~5 Chunks
    const val DETECTION_RANGE = 22.0
    const val DISPLAY_NPC_DETECTION_RANGE = 24.0 // 24.0

    val logger = SkyHanniLogger("mob/detection")

    internal enum class Result {
        Found,
        NotYetFound,
        Illegal,
        SomethingWentWrong,
    }

    internal data class MobResult(val result: Result, val mob: Mob?) {
        companion object {
            val illegal = MobResult(Result.Illegal, null)
            val notYetFound = MobResult(Result.NotYetFound, null)
            val somethingWentWrong = MobResult(Result.SomethingWentWrong, null)
            fun found(mob: Mob) = MobResult(Result.Found, mob)

            fun List<ArmorStand?>.makeMobResult(mob: (List<ArmorStand>) -> Mob?) =
                takeIfAllNotNull()?.let { mob(it)?.let(::found) ?: somethingWentWrong } ?: notYetFound
        }
    }

    private fun MobEvent.typedSet(): MobSet? = when (this) {
        is MobEvent.Spawn.SkyblockMob, is MobEvent.DeSpawn.SkyblockMob -> skyblockMobs
        is MobEvent.Spawn.Summon, is MobEvent.DeSpawn.Summon -> summoningMobs
        is MobEvent.Spawn.Special, is MobEvent.DeSpawn.Special -> special
        is MobEvent.Spawn.DisplayNpc, is MobEvent.DeSpawn.DisplayNpc -> displayNpcs
        is MobEvent.Spawn.Player, is MobEvent.DeSpawn.Player -> players
        else -> null
    }

    @HandleEvent
    private fun onMobSpawn(event: MobEvent.Spawn) {
        entityToMob += event.mob.makeEntityToMobAssociation()
        currentMobs += event.mob
        notSeenMobs += event.mob
        event.typedSet()?.add(event.mob)
    }

    @HandleEvent
    private fun onMobDeSpawn(event: MobEvent.DeSpawn) {
        entityToMob -= event.mob.fullEntityList().toSet()
        currentMobs -= event.mob
        notSeenMobs -= event.mob
        event.typedSet()?.remove(event.mob)
    }
}
