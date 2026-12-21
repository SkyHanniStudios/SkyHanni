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
import at.hannibal2.skyhanni.utils.MobUtils
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matches
import at.hannibal2.skyhanni.utils.StringUtils
import at.hannibal2.skyhanni.utils.StringUtils.removeColor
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
object EntityGroupDetection : EntityDetectionCore<LivingEntity, EntityGroupCandidate>() {

    private const val PET_LABEL_START = "[Lv"

    private val texturedSlots = listOf(EquipmentSlot.HEAD, EquipmentSlot.MAINHAND)
    private val conditions = mutableListOf<() -> Boolean>()
    private val groups = mutableMapOf<Int, EntityGroup>()
    private val memberToGroup = mutableMapOf<Int, EntityGroup>()

    @Volatile
    private var active = false

    override val LivingEntity.entityId: Int get() = id

    override fun LivingEntity.categorize(): EntityGroupCandidate? = when (this) {
        is ArmorStand -> EntityGroupCandidate.STAND
        is RemotePlayer if this.isNpc() -> EntityGroupCandidate.NPC
        else -> null
    }

    override fun LivingEntity.despawn(): Boolean = memberToGroup.remove(id)?.also { if (it.id == id) forget(it) } != null

    override fun LivingEntity.refreshed() = memberToGroup[id]?.refresh(this)

    override fun Retry<LivingEntity, EntityGroupCandidate>.trySpawn(): Boolean {
        if (times >= MAX_RETRIES) return true
        return when (category) {
            EntityGroupCandidate.STAND -> (entity as? ArmorStand)?.let(::trySpawnStand)
            EntityGroupCandidate.NPC -> (entity as? RemotePlayer)?.let(::trySpawnNpc)
        } ?: true
    }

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
            if (groups.isNotEmpty() || current.isNotEmpty()) clearGroups()
            return
        }
        refreshReferences { EntityUtils.getEntityByID(it) as? LivingEntity }
        handleRetries()
        update(EntityUtils.getEntities<LivingEntity>().filter { it is ArmorStand || it is RemotePlayer })
    }

    @HandleEvent
    private fun onWorldChange() = clearGroups()

    @HandleEvent
    private fun onDisconnect() = clearGroups()

    @HandleEvent
    private fun onPacketReceived(event: PacketReceivedEvent) {
        if (!active) return
        when (val packet = event.packet) {
            is ClientboundAddEntityPacket -> onSpawnPacket(packet.id)
            is ClientboundLoginPacket -> forgetPackets()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<LivingEntity>) = retryUngrouped(event.entity)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        if (!active) return
        val before = event.entity.texturedStandBefore() ?: return
        val group = memberToGroup[before.id]
        when {
            group == null -> generateSequence(before) { it.texturedStandBefore() }.forEach(::retryUngrouped)
            group.getNameStand() == null && event.entity.kindByName() != null -> regroup(group)
        }
    }

    private fun retryUngrouped(entity: LivingEntity) {
        if (!active || entity.id in memberToGroup || getRetry(entity) != null) return
        addRetry(entity)
    }

    private fun clearGroups() {
        groups.values.toList().forEach(::forget)
        reset()
        forgetPackets()
    }

    private fun forget(group: EntityGroup) {
        groups -= group.id
        group.entities.forEach { memberToGroup -= it.id }
        EntityGroupEvent.DeSpawn(group).post()
    }

    private fun spawn(group: EntityGroup) {
        groups[group.id] = group
        memberToGroup += group.entities.associate { it.id to group }
        EntityGroupEvent.Spawn(group).post()
    }

    private fun ArmorStand.texturedSlot(): EquipmentSlot? = texturedSlots.firstOrNull { getItemBySlot(it).getSkullTexture() != null }

    private fun ArmorStand.texturedStandBefore(): ArmorStand? = MobUtils.getArmorStand(this, -1)?.takeIf { it.texturedSlot() != null }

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
        val internalName = getItemBySlot(slot).getInternalNameOrNull() ?: return null
        return if (Deployable.entries.any { it.matchesItem(internalName) }) EntityGroupKind.DEPLOYABLE else null
    }

    private fun ArmorStand.groupLead(): ArmorStand =
        generateSequence(this) { stand -> stand.texturedStandBefore()?.takeIf { stand.isPartOf(it) } }.last()

    private fun trySpawnStand(stand: ArmorStand): Boolean {
        if (stand.texturedSlot() == null) return false
        val lead = stand.groupLead()
        if (lead.id == stand.id) return spawnStandGroup(stand)
        if (stand.id !in memberToGroup) groups[lead.id]?.let(::regroup)
        return true
    }

    private fun ArmorStand.groupParts(): List<ArmorStand> =
        generateSequence(this) { last -> MobUtils.getArmorStand(last, 1)?.takeIf { it.isPartOf(this) } }.toList()

    private fun List<ArmorStand>.nameStand(): ArmorStand? = MobUtils.getArmorStand(last(), 1)?.takeIf { it.kindByName() != null }

    private fun spawnStandGroup(lead: ArmorStand): Boolean {
        val slot = lead.texturedSlot() ?: return false
        val parts = lead.groupParts()
        val nameStand = parts.nameStand()
        val kind = nameStand?.kindByName() ?: lead.kindByItem(slot) ?: return false
        spawn(EntityGroup(kind, parts, slot, nameStand))
        return true
    }

    private fun regroup(group: EntityGroup) {
        val parts = (group.lead as? ArmorStand)?.groupParts() ?: return
        group.entities.forEach { memberToGroup -= it.id }
        group.update(parts, parts.nameStand())
        memberToGroup += group.entities.associate { it.id to group }
        EntityGroupEvent.Update(group).post()
    }

    private fun trySpawnNpc(npc: RemotePlayer): Boolean {
        val skin = npc.getSkinTexture() ?: return false
        if (PlayerUtils.getUuid() !in StringUtils.decodeBase64(skin)) return true
        val head = npc.getItemBySlot(EquipmentSlot.HEAD)
        if (head.getSkullTexture() == null && head.get(DataComponents.DYED_COLOR) == null) return false
        val nameStand = MobUtils.getArmorStand(npc, 1)?.takeIf { it.hasCustomName() }
        spawn(EntityGroup(EntityGroupKind.PREVIEW_NPC, listOf(npc), EquipmentSlot.HEAD, nameStand))
        return true
    }
}
