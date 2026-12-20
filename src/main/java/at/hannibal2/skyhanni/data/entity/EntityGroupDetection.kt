package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.entity.EntityDetectionCore.Retry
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
import com.mojang.realmsclient.client.RealmsError.CustomError.retry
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

    private enum class Candidate { STAND, NPC }

    private const val MAX_RETRIES = 20 * 5
    private const val SETTLE_TICKS = 3
    private const val MAX_PARTS = 4
    private const val DETECTION_RANGE = 32.0
    private const val PET_LABEL_START = "[Lv"

    private val texturedSlots = listOf(EquipmentSlot.HEAD, EquipmentSlot.MAINHAND)
    private val conditions = mutableListOf<() -> Boolean>()
    private val groups = mutableMapOf<Int, EntityGroup>()
    private val memberToGroup = mutableMapOf<Int, EntityGroup>()
    private val givenUp = mutableSetOf<Int>()

    @Volatile
    private var active = false

    private val core = object : EntityDetectionCore<LivingEntity, Candidate>(MAX_RETRIES) {
        override val LivingEntity.entityId: Int get() = id

        override fun LivingEntity.categorize(): Candidate? = when (this) {
            is ArmorStand -> Candidate.STAND
            is RemotePlayer if this.isNpc() -> Candidate.NPC
            else -> null
        }

        override fun LivingEntity.despawn(): Boolean = groups.remove(id)?.also { forget(it) } != null

        override fun LivingEntity.refreshed() = memberToGroup[id]?.refresh(this)

        override fun Retry<LivingEntity, Candidate>.outsideRange(): Boolean =
            entity.getLorenzVec().distanceChebyshevIgnoreY(LocationUtils.playerLocation()) > DETECTION_RANGE

        override fun Retry<LivingEntity, Candidate>.trySpawn(): Boolean = entity.let { entity ->
            if (givenUp.remove(entity.id)) return true
            return when (entity) {
                is ArmorStand -> trySpawnStand(entity, times)
                is RemotePlayer -> trySpawnNpc(entity)
                else -> true
            }
        }

        override fun Retry<LivingEntity, Candidate>.missed() {
            givenUp += entity.id
        }
    }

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
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<ArmorStand>) = retryUngrouped(event.entity)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<RemotePlayer>) = retryUngrouped(event.entity)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        if (!active) return
        for (offset in 1..MAX_PARTS) {
            val stand = MobUtils.getArmorStand(event.entity, -offset)?.takeIf { it.texturedSlot() != null } ?: return
            retryUngrouped(stand)
        }
    }

    private fun retryUngrouped(entity: LivingEntity) {
        if (!active || entity.id in memberToGroup || core.getRetry(entity) != null) return
        givenUp -= entity.id
        core.addRetry(entity)
    }

    private fun reset() {
        groups.values.toList().also { groups.clear() }.forEach(::forget)
        memberToGroup.clear()
        givenUp.clear()
        core.reset()
        core.forgetPackets()
    }

    private fun forget(group: EntityGroup) {
        group.entities.forEach { memberToGroup -= it.id }
        EntityGroupEvent.DeSpawn(group).post()
    }

    private fun spawn(group: EntityGroup) {
        groups[group.id] = group
        memberToGroup += group.entities.associate { it.id to group }
        EntityGroupEvent.Spawn(group).post()
    }

    private fun ArmorStand.texturedSlot(): EquipmentSlot? = texturedSlots.firstOrNull { getItemBySlot(it).getSkullTexture() != null }

    private fun ArmorStand.isPartOf(lead: ArmorStand): Boolean =
        texturedSlot() != null && blockPosition() == lead.blockPosition() && yRot == lead.yRot

    private fun ArmorStand.kindByName(): EntityGroupKind? {
        val name = customName?.string?.removeColor() ?: return null
        return when {
            name.startsWith(PET_LABEL_START) -> EntityGroupKind.PET
            Deployable.entries.any { it.pattern.matches(name) } -> EntityGroupKind.DEPLOYABLE
            else -> null
        }
    }

    private fun ArmorStand.kindByItem(slot: EquipmentSlot): EntityGroupKind? {
        val internalName = getItemBySlot(slot).getInternalNameOrNull()?.asString() ?: return null
        return if (Deployable.entries.any { it.matchesItem(internalName) }) EntityGroupKind.DEPLOYABLE else null
    }

    private fun trySpawnStand(stand: ArmorStand, tries: Int): Boolean {
        val slot = stand.texturedSlot() ?: return false
        val previous = MobUtils.getArmorStand(stand, -1)
        if (previous?.texturedSlot() != null && stand.isPartOf(previous)) return true
        if (tries < SETTLE_TICKS) return false
        val parts = generateSequence(stand) { last ->
            MobUtils.getArmorStand(last, 1)?.takeIf { it.isPartOf(stand) }
        }.take(MAX_PARTS).toList()
        val nameStand = MobUtils.getArmorStand(parts.last(), 1)
        val nameKind = nameStand?.kindByName()
        val kind = nameKind ?: stand.kindByItem(slot) ?: return false
        spawn(EntityGroup(kind, parts, slot, if (nameKind != null) nameStand else null))
        return true
    }

    private fun trySpawnNpc(npc: RemotePlayer): Boolean {
        val viewer = MinecraftCompat.localPlayerOrNull ?: return false
        val profileId = npc.getSkinTexture()?.let(SkullTextureUtils::profileId)
        if (profileId != viewer.uuid.toString().replace("-", "")) return true
        val head = npc.getItemBySlot(EquipmentSlot.HEAD)
        if (head.getSkullTexture() == null && head.get(DataComponents.DYED_COLOR) == null) return false
        val nameStand = MobUtils.getArmorStand(npc, 1)?.takeIf { it.hasCustomName() }
        spawn(EntityGroup(EntityGroupKind.PREVIEW_NPC, listOf(npc), EquipmentSlot.HEAD, nameStand))
        return true
    }
}
