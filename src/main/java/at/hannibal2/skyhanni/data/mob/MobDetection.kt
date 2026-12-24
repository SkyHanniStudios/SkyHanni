package at.hannibal2.skyhanni.data.mob

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.mob.MobFilter.isDisplayNpc
import at.hannibal2.skyhanni.data.mob.MobFilter.isRealPlayer
import at.hannibal2.skyhanni.data.mob.MobFilter.isSkyBlockMob
import at.hannibal2.skyhanni.events.DebugDataCollectEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityHurtEvent
import at.hannibal2.skyhanni.events.entity.update.EntityHealthUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.test.DevApi
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.drainForEach
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.put
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.refreshReference
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.getLorenzVec
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ambient.Bat
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.entity.npc.villager.Villager
import net.minecraft.world.entity.player.Player
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import at.hannibal2.skyhanni.events.MobEvent.DeSpawn as DeSpawnEvent
import at.hannibal2.skyhanni.events.MobEvent.FirstSeen as FirstSeenEvent
import at.hannibal2.skyhanni.events.MobEvent.Hurt as HurtEvent
import at.hannibal2.skyhanni.events.MobEvent.Spawn as SpawnEvent

@SkyHanniModule
object MobDetection {

    /* Unsupported Entities
        Nicked Players
        Odonata
        Silk Worm
        Fairy (in Dungeon)
        Totem of Corruption
        Worm
        Scatha
        Butterfly
        Exe
        Wai
        Zee
     */

    private const val MAX_RETRIES = 20 * 5

    private val mainToggle get() = DevApi.mainToggles.mobDetection

    private val shouldClear: AtomicBoolean = AtomicBoolean(false)

    private fun mobDetectionReset() {
        MobData.currentMobs.map {
            it.createDeSpawnEvent()
        }.forEach { it.post() }
        MobData.retries.clear()
    }

    @OptIn(AllEntitiesGetter::class)
    @HandleEvent
    private fun onTick() {
        if (shouldClear.get()) { // Needs to work outside skyblock since it needs clearing when leaving skyblock and joining limbo
            mobDetectionReset()
            shouldClear.set(false)
        }
        @Suppress("InSkyBlockEarlyReturn")
        if (!SkyBlockUtils.inSkyBlock) return

        handleMobsFromPacket()

        handleRetries()

        MobData.previousEntityLiving.clear()
        MobData.previousEntityLiving.addAll(MobData.currentEntityLiving)
        MobData.currentEntityLiving.clear()
        MobData.currentEntityLiving.addAll(
            EntityUtils.getEntities<LivingEntity>()
                .filter { it !is ArmorStand && it !is LocalPlayer },
        )

        if (!mainToggle) {
            MobData.currentEntityLiving.clear() // Naturally removing the mobs using the despawn
        }

        (MobData.currentEntityLiving - MobData.previousEntityLiving).forEach { addRetry(it) } // Spawn
        (MobData.previousEntityLiving - MobData.currentEntityLiving).forEach { entityDeSpawn(it) } // Despawn

        MobData.notSeenMobs.removeIf(::canBeSeen)

        if (!mainToggle) {
            mobDetectionReset() // Ensure that all mobs are cleared 100%
        }
    }

    /** Splits the entity into player, displayNPC and other */
    private fun LivingEntity.getRoughType() = when {
        this is Player && this.isRealPlayer() -> PLAYER
        this.isDisplayNpc() -> MobCategory.DISPLAY_NPC
        this.isSkyBlockMob() && !islandException() -> BASIC
        else -> null
    }

    private fun addRetry(entity: LivingEntity) = entity.getRoughType()?.let { type ->
        val re = MobData.RetryEntityInstancing(entity, 0, type)
        MobData.retries.put(re.toKeyValuePair())
    }

    private fun removeRetry(entity: LivingEntity) = MobData.retries.remove(entity.id)

    private fun getRetry(entity: LivingEntity) = MobData.retries[entity.id]

    /** @return always true */
    private fun mobDetectionError(string: String) = MobData.logger.log(string).let { true }

    private fun canBeSeen(mob: Mob): Boolean {
        val isVisible = !mob.isInvisible() && mob.canBeSeen()
        if (isVisible) {
            when (mob.category) {
                PLAYER -> FirstSeenEvent.Player(mob)
                SUMMON -> FirstSeenEvent.Summon(mob)
                SPECIAL -> FirstSeenEvent.Special(mob)
                PROJECTILE -> FirstSeenEvent.Projectile(mob)
                DISPLAY_NPC -> FirstSeenEvent.DisplayNpc(mob)
                BASIC, DUNGEON, BOSS, SLAYER -> FirstSeenEvent.SkyblockMob(mob)
            }.post()
        }
        return isVisible
    }

    /**@return a false means that it should try again (later)*/
    @Suppress("ReturnCount")
    private fun entitySpawn(entity: LivingEntity, roughCategory: MobCategory): Boolean {
        when (roughCategory) {
            PLAYER -> SpawnEvent.Player(MobFactories.player(entity)).post()

            DISPLAY_NPC -> return MobFilter.createDisplayNpc(entity)
            BASIC -> {
                val [result, mob] = MobFilter.createSkyblockEntity(entity)
                when (result) {
                    NotYetFound -> return false
                    Illegal -> return true // Remove entity from the spawning queue
                    SomethingWentWrong -> return mobDetectionError("Something Went Wrong!")
                    Found -> {
                        if (mob == null) return mobDetectionError("Mob is null even though result is Found")
                        when (mob.category) {
                            SUMMON -> SpawnEvent.Summon(mob)
                            BASIC, DUNGEON, BOSS, SLAYER -> SpawnEvent.SkyblockMob(mob)
                            SPECIAL -> SpawnEvent.Special(mob)
                            PROJECTILE -> SpawnEvent.Projectile(mob)
                            DISPLAY_NPC -> SpawnEvent.DisplayNpc(mob) // Needed for some special cases
                            PLAYER -> return mobDetectionError("An Player Ended Here. How?")
                        }.post()
                    }
                }
            }

            else -> return true
        }
        return true
    }

    private val entityFromPacket = ConcurrentLinkedQueue<Pair<EntityPacketType, Int>>()

    /** For mobs that have default health of the entity */
    private enum class EntityPacketType {
        SPIRIT_BAT,
        VILLAGER,
        CREEPER_VAIL,
    }

    /** Handles some mobs that have default health of the entity, specially using the [EntityHealthUpdateEvent] */
    private fun handleMobsFromPacket() = entityFromPacket.drainForEach { [type, id] ->
        when (type) {
            EntityPacketType.SPIRIT_BAT -> {
                val entity = EntityUtils.getEntityByID(id) as? Bat ?: return@drainForEach
                if (MobData.entityToMob[entity] != null) return@drainForEach
                removeRetry(entity)
                SpawnEvent.Projectile(MobFactories.projectile(entity, "Spirit Scepter Bat")).post()
            }

            EntityPacketType.VILLAGER -> {
                val entity = EntityUtils.getEntityByID(id) as? Villager ?: return@drainForEach
                val mob = MobData.entityToMob[entity]
                if (mob != null && mob.category == DISPLAY_NPC) {
                    DeSpawnEvent.DisplayNpc(mob)
                    addRetry(entity)
                    return@drainForEach
                }
                getRetry(entity)?.let {
                    if (it.roughCategory == DISPLAY_NPC) {
                        removeRetry(entity)
                        addRetry(entity)
                    }
                }
            }

            EntityPacketType.CREEPER_VAIL -> {
                val entity = EntityUtils.getEntityByID(id) as? Creeper ?: return@drainForEach
                if (MobData.entityToMob[entity] != null) return@drainForEach
                if (!entity.isPowered) return@drainForEach
                removeRetry(entity)
                SpawnEvent.Special(MobFactories.special(entity, "Creeper Veil")).post()
            }
        }
    }

    @HandleEvent
    private fun onEntityHealthUpdate(event: EntityHealthUpdateEvent) = when (event.entity) {
        is Villager if event.health != 20 -> {
            entityFromPacket.add(EntityPacketType.VILLAGER to event.entity.id)
        }

        is Creeper if event.health == 20 -> {
            entityFromPacket.add(EntityPacketType.CREEPER_VAIL to event.entity.id)
        }

        else -> {}
    }

    private fun islandException(): Boolean = when (SkyBlockUtils.currentIsland) {
        IslandType.GARDEN_GUEST -> true
        IslandType.PRIVATE_ISLAND_GUEST -> true
        else -> false
    }

    @HandleEvent
    private fun onEntityHurt(event: EntityHurtEvent<LivingEntity>) {
        MobData.entityToMob[event.entity]?.let { postMobHurtEvent(it, event.source, event.amount) }
    }

    private fun entityDeSpawn(entity: LivingEntity) {
        MobData.entityToMob[entity]?.createDeSpawnEvent()?.post() ?: removeRetry(entity)
    }

    private fun Mob.createDeSpawnEvent() = when (this.category) {
        PLAYER -> DeSpawnEvent.Player(this)
        SUMMON -> DeSpawnEvent.Summon(this)
        SPECIAL -> DeSpawnEvent.Special(this)
        PROJECTILE -> DeSpawnEvent.Projectile(this)
        DISPLAY_NPC -> DeSpawnEvent.DisplayNpc(this)
        BASIC, DUNGEON, BOSS, SLAYER -> DeSpawnEvent.SkyblockMob(this)
    }

    private fun postMobHurtEvent(mob: Mob, source: DamageSource, amount: Float) = when (mob.category) {
        PLAYER -> HurtEvent.Player(mob, source, amount)
        SUMMON -> HurtEvent.Summon(mob, source, amount)
        SPECIAL -> HurtEvent.Special(mob, source, amount)
        PROJECTILE -> HurtEvent.Projectile(mob, source, amount)
        DISPLAY_NPC -> HurtEvent.DisplayNpc(mob, source, amount)
        BASIC, DUNGEON, BOSS, SLAYER -> HurtEvent.SkyblockMob(mob, source, amount)
    }.post()

    private fun handleRetries() = MobData.retries.iterator().let { iterator ->
        iterator.forEach { [_, retry] ->
            if (MobData.externRemoveOfRetryAmount > 0) {
                iterator.remove()
                MobData.externRemoveOfRetryAmount--
                return@forEach
            }

            if (retry.outsideRange()) return@forEach

            val entity = retry.entity
            if (retry.times == MAX_RETRIES) {
                MobData.logger.log(
                    "`${entity.name.formattedTextCompatLessResets()}`${entity.id} missed {\n " +
                        "is already Found: ${MobData.entityToMob[entity] != null})." +
                        "\n Position: ${entity.getLorenzVec()}\n " +
                        "DistanceC: ${
                            entity.getLorenzVec().distanceChebyshevIgnoreY(LocationUtils.playerLocation())
                        }\n" +
                        "Relative Position: ${entity.getLorenzVec() - LocationUtils.playerLocation()}\n " +
                        "}",
                )
                // Uncomment this to make it closed a loop
                // iterator.remove()
                // continue
            }
            if (!entitySpawn(entity, retry.roughCategory)) {
                retry.times++
                return@forEach
            }
            iterator.remove()
        }
    }

    @HandleEvent
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<LivingEntity>) = event.entity.refreshReferences()

    private fun LivingEntity.refreshReferences() {
        getRetry(this)?.entity = this
        MobData.currentEntityLiving.refreshReference(this)
        MobData.previousEntityLiving.refreshReference(this)
        MobData.entityToMob[this]?.internalUpdateOfEntity(this)
    }

    @HandleEvent
    private fun onWorldChange() {
        shouldClear.set(true)
    }

    @HandleEvent
    private fun onDisconnect() {
        shouldClear.set(true)
    }

    @HandleEvent
    private fun onDebugDataCollect(event: DebugDataCollectEvent) {
        event.title("Mob Detection")
        if (!mainToggle) {
            event.addData("Mob Detection is manually disabled!")
        } else {
            event.addIrrelevant {
                add("normal enabled")
                add("Active Mobs: ${MobData.currentMobs.size}")
                val inDistanceMobs = MobData.retries.count { it.value.outsideRange() }
                add("Searching for Mobs: ${MobData.retries.size - inDistanceMobs}")
                add("Mobs over Max Search Count: ${MobData.retries.count { it.value.times > MAX_RETRIES }}")
                add("Mobs outside of Range: $inDistanceMobs")
            }
        }
    }

}
