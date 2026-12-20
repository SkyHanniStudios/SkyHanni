package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.entity.EntityGroupEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.packet.PacketReceivedEvent
import at.hannibal2.skyhanni.features.combat.Deployable
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getSkinTexture
import at.hannibal2.skyhanni.utils.EntityUtils.isNpc
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalNameOrNull
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.LocationUtils
import at.hannibal2.skyhanni.utils.MobUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.SkullTextureUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import at.hannibal2.skyhanni.utils.getLorenzVec
import net.minecraft.client.player.RemotePlayer
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundLoginPacket
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand

/**
 * Detects pets, deployables and preview NPCs as entity groups.
 */
@SkyHanniModule
object EntityGroupDetection {

    private enum class Candidate {
        STAND,
        NPC,
    }

    private const val MAX_RETRIES = 20 * 5
    private const val SETTLE_TICKS = 3
    private const val MAX_PARTS = 4
    private const val DETECTION_RANGE = 32.0
    private const val PET_LABEL_START = "[Lv"

    private val conditions = mutableListOf<() -> Boolean>()
    private val groups = mutableMapOf<Int, EntityGroup>()
    private val memberToGroup = mutableMapOf<Int, EntityGroup>()
    private val givenUp = mutableSetOf<Int>()

    @Volatile
    private var active = false

    private object CoreHandler : EntityDetectionCore.Handler<LivingEntity, Candidate> {
        override fun idOf(entity: LivingEntity): Int = entity.id

        override fun categorize(entity: LivingEntity): Candidate? = when {
            entity is ArmorStand -> Candidate.STAND
            entity is RemotePlayer && entity.isNpc() -> Candidate.NPC
            else -> null
        }

        override fun outsideRange(entity: LivingEntity, category: Candidate): Boolean =
            entity.getLorenzVec().distanceChebyshevIgnoreY(LocationUtils.playerLocation()) > DETECTION_RANGE

        override fun trySpawn(entity: LivingEntity, category: Candidate): Boolean {
            if (givenUp.remove(entity.id)) return true
            return when (entity) {
                is ArmorStand -> trySpawnStand(entity)
                is RemotePlayer -> trySpawnNpc(entity)
                else -> true
            }
        }

        override fun despawn(entity: LivingEntity): Boolean {
            val group = groups.remove(entity.id) ?: return false
            forget(group)
            return true
        }

        override fun missed(retry: EntityDetectionCore.Retry<LivingEntity, Candidate>) {
            givenUp += retry.entity.id
        }

        override fun refreshed(entity: LivingEntity) {
            memberToGroup[entity.id]?.refresh(entity)
        }
    }

    private val core = EntityDetectionCore(CoreHandler, MAX_RETRIES)

    val currentGroups: Collection<EntityGroup> get() = groups.values

    fun groupOf(entity: Entity): EntityGroup? = memberToGroup[entity.id]

    fun enableWhile(condition: () -> Boolean) {
        conditions += condition
    }

    @OptIn(AllEntitiesGetter::class)
    @HandleEvent(onlyOnSkyblock = true)
    private fun onTick() {
        active = conditions.any { it() }
        if (!active) {
            if (groups.isNotEmpty() || core.current.isNotEmpty()) reset()
            return
        }
        core.refreshReferences { EntityUtils.getEntityByID(it) as? LivingEntity }
        core.handleRetries()
        core.update(EntityUtils.getEntities<LivingEntity>().filter { it is ArmorStand || it is RemotePlayer })
    }

    @HandleEvent
    private fun onWorldChange() = reset()

    @HandleEvent
    private fun onDisconnect() = reset()

    @HandleEvent
    private fun onPacketReceived(event: PacketReceivedEvent) {
        if (!active) return
        when (val packet = event.packet) {
            is ClientboundAddEntityPacket -> core.onSpawnPacket(packet.id)
            is ClientboundLoginPacket -> core.forgetPackets()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onStandEquipmentUpdate(event: EntityEquipmentUpdateEvent<ArmorStand>) = retryUngrouped(event.entity)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onNpcEquipmentUpdate(event: EntityEquipmentUpdateEvent<RemotePlayer>) = retryUngrouped(event.entity)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        if (!active) return
        for (offset in 1..MAX_PARTS) {
            val stand = MobUtils.getArmorStand(event.entity, -offset) ?: return
            if (stand.texturedSlot() == null) return
            retryUngrouped(stand)
        }
    }

    private fun retryUngrouped(entity: LivingEntity) {
        if (!active || entity.id in memberToGroup || core.getRetry(entity) != null) return
        givenUp -= entity.id
        core.addRetry(entity)
    }

    private fun reset() {
        val gone = groups.values.toList()
        groups.clear()
        gone.forEach { forget(it) }
        memberToGroup.clear()
        givenUp.clear()
        core.clear()
        core.forgetPackets()
    }

    private fun forget(group: EntityGroup) {
        group.entities.forEach { memberToGroup.remove(it.id) }
        EntityGroupEvent.DeSpawn(group).post()
    }

    private fun spawn(group: EntityGroup) {
        groups[group.id] = group
        group.entities.forEach { memberToGroup[it.id] = group }
        EntityGroupEvent.Spawn(group).post()
    }

    private fun ArmorStand.texturedSlot(): EquipmentSlot? =
        listOf(EquipmentSlot.HEAD, EquipmentSlot.MAINHAND).firstOrNull { getItemBySlot(it).getSkullTexture() != null }

    private fun ArmorStand.isPartOf(lead: ArmorStand): Boolean =
        texturedSlot() != null && blockPosition() == lead.blockPosition() && yRot == lead.yRot

    private fun trySpawnStand(stand: ArmorStand): Boolean {
        val slot = stand.texturedSlot() ?: return false
        val previous = MobUtils.getArmorStand(stand, -1)
        if (previous?.texturedSlot() != null && stand.isPartOf(previous)) return true
        if ((core.getRetry(stand)?.times ?: 0) < SETTLE_TICKS) return false
        val parts = generateSequence(stand) { last ->
            MobUtils.getArmorStand(last, 1)?.takeIf { it.isPartOf(stand) }
        }.take(MAX_PARTS).toList()
        val named = MobUtils.getArmorStand(parts.last(), 1)?.takeIf { it.hasCustomName() }
        val nameKind = named?.customName?.string?.removeColor()?.let { nameKind(it) }
        val kind = nameKind ?: itemKind(stand, slot) ?: return false
        spawn(EntityGroup(kind, parts, slot, if (nameKind != null) named else null))
        return true
    }

    private fun nameKind(name: String): EntityGroupKind? = when {
        name.startsWith(PET_LABEL_START) -> EntityGroupKind.PET
        Deployable.entries.any { it.pattern.matches(name) } -> EntityGroupKind.DEPLOYABLE
        else -> null
    }

    private fun itemKind(stand: ArmorStand, slot: EquipmentSlot): EntityGroupKind? {
        val internalName = stand.getItemBySlot(slot).getInternalNameOrNull()?.asString() ?: return null
        return if (Deployable.entries.any { it.matchesItem(internalName) }) EntityGroupKind.DEPLOYABLE else null
    }

    private fun trySpawnNpc(npc: RemotePlayer): Boolean {
        val viewer = MinecraftCompat.localPlayerOrNull ?: return false
        val profileId = npc.getSkinTexture()?.let { SkullTextureUtils.profileId(it) }
        if (profileId != viewer.uuid.toString().replace("-", "")) return true
        val head = npc.getItemBySlot(EquipmentSlot.HEAD)
        if (head.getSkullTexture() == null && head.get(DataComponents.DYED_COLOR) == null) return false
        val nameStand = MobUtils.getArmorStand(npc, 1)?.takeIf { it.hasCustomName() }
        spawn(EntityGroup(EntityGroupKind.PREVIEW_NPC, listOf(npc), EquipmentSlot.HEAD, nameStand))
        return true
    }
}
