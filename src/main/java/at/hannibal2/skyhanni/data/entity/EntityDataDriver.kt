package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.data.ElectionApi.derpy
import at.hannibal2.skyhanni.events.entity.generic.EntityDamageEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityDeathEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityHurtEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityStatusEvent
import at.hannibal2.skyhanni.events.entity.update.EntityAttributeUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEffectUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityHealthUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityPassengersUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntitySyncedDataUpdateEvent
import at.hannibal2.skyhanni.utils.compat.DamageSourceCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.player.RemotePlayer
import net.minecraft.core.Holder
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.world.effect.MobEffect
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityEvent
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.boss.wither.WitherBoss
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player

/** Brackets how vanilla applies one clientbound entity packet on the main thread: reads before, runs vanilla, posts after. */
object EntityDataDriver {

    private val healthIgnored = setOf(
        ArmorStand::class.java,
        ExperienceOrb::class.java,
        ItemEntity::class.java,
        ItemFrame::class.java,
        RemotePlayer::class.java,
        LocalPlayer::class.java,
    )

    @JvmStatic
    fun handle(packet: Packet<*>, vanilla: Runnable) =
        MinecraftCompat.localWorldOrNull?.let { packet.drive(it, vanilla) } ?: vanilla.run()

    @JvmStatic
    fun enterWorld(entity: Entity) {
        EntityEnterWorldEvent(entity).post()
    }

    @JvmStatic
    fun leaveWorld(entity: Entity) {
        EntityLeaveWorldEvent(entity).post()
    }

    private fun Packet<*>.drive(level: ClientLevel, vanilla: Runnable): Unit? = when (this) {
        is ClientboundSetEntityDataPacket -> level.getEntity(id())?.driveSyncedData(this, vanilla)
        is ClientboundSetEquipmentPacket -> (level.getEntity(entity) as? LivingEntity)?.driveEquipment(this, vanilla)
        is ClientboundUpdateAttributesPacket -> (level.getEntity(entityId) as? LivingEntity)?.driveAttributes(this, vanilla)
        is ClientboundUpdateMobEffectPacket -> (level.getEntity(entityId) as? LivingEntity)?.driveEffect(effect, vanilla)
        is ClientboundRemoveMobEffectPacket -> (getEntity(level) as? LivingEntity)?.driveEffect(effect(), vanilla)
        is ClientboundSetPassengersPacket -> level.getEntity(vehicle)?.drivePassengers(vanilla)
        is ClientboundEntityEventPacket -> getEntity(level)?.driveStatus(eventId, vanilla)
        is ClientboundHurtAnimationPacket -> level.getEntity(id())?.driveHurt(vanilla)
        is ClientboundDamageEventPacket -> level.getEntity(entityId())?.driveDamage(this, vanilla)
        else -> null
    }

    private fun Entity.driveSyncedData(packet: ClientboundSetEntityDataPacket, vanilla: Runnable) = packet.packedItems().map { item ->
        EntityDataAccessor(item.id(), item.serializer()).let {
            EntitySyncedDataUpdateEvent.Change(it, entityData.get(it), item.value())
        }
    }.also { vanilla.run() }.let { changes ->
        EntitySyncedDataUpdateEvent(this, changes).post()
        changes.forEach { change ->
            when (change.accessor) {
                Entity.DATA_CUSTOM_NAME -> EntityCustomNameUpdateEvent(this, customName).post()
                LivingEntity.DATA_HEALTH_ID -> (this as? LivingEntity)?.postHealth(change.value)
            }
        }
    }

    private fun LivingEntity.postHealth(value: Any?) = (value as? Float)?.toInt()
        ?.takeUnless { javaClass in healthIgnored || (this is WitherBoss && it == 300 && id < 0) }
        ?.let { EntityHealthUpdateEvent(this, it.derpy()).post() }

    private fun LivingEntity.driveEquipment(packet: ClientboundSetEquipmentPacket, vanilla: Runnable) =
        packet.slots.map { it to getItemBySlot(it.first) }.also { vanilla.run() }.forEach { [slot, old] ->
            EntityEquipmentUpdateEvent(this, slot.first, slot.second, old).post()
        }

    private fun LivingEntity.driveAttributes(packet: ClientboundUpdateAttributesPacket, vanilla: Runnable) =
        packet.values.map { it to attributes.getInstance(it.attribute())?.baseValue }.also { vanilla.run() }.forEach { [snapshot, old] ->
            if (old != null) EntityAttributeUpdateEvent(this, snapshot.attribute(), old, snapshot.base()).post()
        }

    private fun LivingEntity.driveEffect(effect: Holder<MobEffect>, vanilla: Runnable) {
        getEffect(effect).also { vanilla.run() }.let { EntityEffectUpdateEvent(this, effect, it).post() }
    }

    private fun Entity.drivePassengers(vanilla: Runnable) {
        passengers.toList().also { vanilla.run() }.let { EntityPassengersUpdateEvent(this, it, passengers.toList()).post() }
    }

    private fun Entity.driveStatus(status: Byte, vanilla: Runnable) {
        vanilla.run()
        EntityStatusEvent(this, status).post()
        if (status == EntityEvent.DEATH && this is LivingEntity && this !is Player) EntityDeathEvent(this).post()
    }

    private fun Entity.driveHurt(vanilla: Runnable) {
        vanilla.run()
        EntityHurtEvent(this, DamageSourceCompat.generic, 0.0f).post()
    }

    private fun Entity.driveDamage(packet: ClientboundDamageEventPacket, vanilla: Runnable) {
        vanilla.run()
        EntityDamageEvent(this, packet.getSource(level())).post()
    }
}
