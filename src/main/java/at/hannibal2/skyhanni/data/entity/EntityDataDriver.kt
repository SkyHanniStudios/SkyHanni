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
import at.hannibal2.skyhanni.utils.ReflectionUtils.findGenericSuperclassTypeArgument
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.compat.DamageSourceCompat
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.player.RemotePlayer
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
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityEvent
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.boss.wither.WitherBoss
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player

/** Brackets how vanilla applies one clientbound entity packet on the main thread: [before] reads, vanilla runs, [after] posts. */
abstract class EntityDataDriver<P : Packet<*>, E : Entity, S> {

    private val packetClass by lazy { findGenericSuperclassTypeArgument<EntityDataDriver<*, *, *>, P>() }

    protected abstract fun P.target(level: ClientLevel): E?
    protected abstract fun E.before(packet: P): S
    protected abstract fun E.after(packet: P, before: S)

    private fun accept(packet: Packet<*>, vanilla: Runnable) = packetClass.cast(packet).drive(vanilla)

    private fun P.drive(vanilla: Runnable) = MinecraftCompat.localWorldOrNull?.let { target(it) }?.bracket(this, vanilla) ?: vanilla.run()

    private fun E.bracket(packet: P, vanilla: Runnable) = before(packet).also { vanilla.run() }.let { after(packet, it) }

    companion object {
        private val drivers: Map<Class<*>, EntityDataDriver<*, *, *>> by lazy {
            listOf(
                SyncedDataDriver,
                EquipmentDriver,
                AttributeDriver,
                EffectUpdateDriver,
                EffectRemoveDriver,
                PassengerDriver,
                StatusDriver,
                HurtDriver,
                DamageDriver,
            ).associateBy<EntityDataDriver<*, *, *>, Class<*>> { it.packetClass }
        }

        @JvmStatic
        fun handle(packet: Packet<*>, vanilla: Runnable) = drivers[packet.javaClass]?.accept(packet, vanilla) ?: vanilla.run()

        @JvmStatic
        fun enterWorld(entity: Entity) {
            EntityEnterWorldEvent(entity).post()
        }

        @JvmStatic
        fun leaveWorld(entity: Entity) {
            EntityLeaveWorldEvent(entity).post()
        }
    }
}

private object SyncedDataDriver : EntityDataDriver<ClientboundSetEntityDataPacket, Entity, List<EntitySyncedDataUpdateEvent.Change>>() {

    private val healthIgnored = setOf(
        ArmorStand::class.java,
        ExperienceOrb::class.java,
        ItemEntity::class.java,
        ItemFrame::class.java,
        RemotePlayer::class.java,
        LocalPlayer::class.java,
    )

    override fun ClientboundSetEntityDataPacket.target(level: ClientLevel): Entity? = level.getEntity(id())

    override fun Entity.before(packet: ClientboundSetEntityDataPacket): List<EntitySyncedDataUpdateEvent.Change> =
        packet.packedItems().map { item ->
            EntityDataAccessor(item.id(), item.serializer()).let {
                EntitySyncedDataUpdateEvent.Change(it, entityData.get(it), item.value())
            }
        }

    override fun Entity.after(packet: ClientboundSetEntityDataPacket, before: List<EntitySyncedDataUpdateEvent.Change>) {
        EntitySyncedDataUpdateEvent(this, before).post()
        before.forEach { change ->
            when (change.accessor) {
                Entity.DATA_CUSTOM_NAME -> EntityCustomNameUpdateEvent(this, customName).post()
                LivingEntity.DATA_HEALTH_ID -> (this as? LivingEntity)?.postHealth(change.value)
            }
        }
    }

    private fun LivingEntity.postHealth(value: Any?) = (value as? Float)?.toInt()
        ?.takeUnless { javaClass in healthIgnored || (this is WitherBoss && it == 300 && id < 0) }
        ?.let { EntityHealthUpdateEvent(this, it.derpy()).post() }
}

private object EquipmentDriver : EntityDataDriver<ClientboundSetEquipmentPacket, LivingEntity, List<SafeItemStack>>() {

    override fun ClientboundSetEquipmentPacket.target(level: ClientLevel): LivingEntity? = level.getEntity(entity) as? LivingEntity

    override fun LivingEntity.before(packet: ClientboundSetEquipmentPacket): List<SafeItemStack> =
        packet.slots.map { getItemBySlot(it.first) }

    override fun LivingEntity.after(packet: ClientboundSetEquipmentPacket, before: List<SafeItemStack>) {
        packet.slots.zip(before).forEach { [slot, old] -> EntityEquipmentUpdateEvent(this, slot.first, slot.second, old).post() }
    }
}

private object AttributeDriver : EntityDataDriver<ClientboundUpdateAttributesPacket, LivingEntity, List<Double?>>() {

    override fun ClientboundUpdateAttributesPacket.target(level: ClientLevel): LivingEntity? = level.getEntity(entityId) as? LivingEntity

    override fun LivingEntity.before(packet: ClientboundUpdateAttributesPacket): List<Double?> =
        packet.values.map { attributes.getInstance(it.attribute())?.baseValue }

    override fun LivingEntity.after(packet: ClientboundUpdateAttributesPacket, before: List<Double?>) {
        packet.values.zip(before).forEach { [snapshot, old] ->
            if (old != null) EntityAttributeUpdateEvent(this, snapshot.attribute(), old, snapshot.base()).post()
        }
    }
}

private object EffectUpdateDriver : EntityDataDriver<ClientboundUpdateMobEffectPacket, LivingEntity, MobEffectInstance?>() {

    override fun ClientboundUpdateMobEffectPacket.target(level: ClientLevel): LivingEntity? = level.getEntity(entityId) as? LivingEntity

    override fun LivingEntity.before(packet: ClientboundUpdateMobEffectPacket): MobEffectInstance? = getEffect(packet.effect)

    override fun LivingEntity.after(packet: ClientboundUpdateMobEffectPacket, before: MobEffectInstance?) {
        EntityEffectUpdateEvent(this, packet.effect, before).post()
    }
}

private object EffectRemoveDriver : EntityDataDriver<ClientboundRemoveMobEffectPacket, LivingEntity, MobEffectInstance?>() {

    override fun ClientboundRemoveMobEffectPacket.target(level: ClientLevel): LivingEntity? = getEntity(level) as? LivingEntity

    override fun LivingEntity.before(packet: ClientboundRemoveMobEffectPacket): MobEffectInstance? = getEffect(packet.effect())

    override fun LivingEntity.after(packet: ClientboundRemoveMobEffectPacket, before: MobEffectInstance?) {
        EntityEffectUpdateEvent(this, packet.effect(), before).post()
    }
}

private object PassengerDriver : EntityDataDriver<ClientboundSetPassengersPacket, Entity, List<Entity>>() {

    override fun ClientboundSetPassengersPacket.target(level: ClientLevel): Entity? = level.getEntity(vehicle)

    override fun Entity.before(packet: ClientboundSetPassengersPacket): List<Entity> = passengers.toList()

    override fun Entity.after(packet: ClientboundSetPassengersPacket, before: List<Entity>) {
        EntityPassengersUpdateEvent(this, before, passengers.toList()).post()
    }
}

private object StatusDriver : EntityDataDriver<ClientboundEntityEventPacket, Entity, Unit>() {

    override fun ClientboundEntityEventPacket.target(level: ClientLevel): Entity? = getEntity(level)

    override fun Entity.before(packet: ClientboundEntityEventPacket) = Unit

    override fun Entity.after(packet: ClientboundEntityEventPacket, before: Unit) {
        EntityStatusEvent(this, packet.eventId).post()
        if (packet.eventId == EntityEvent.DEATH && this is LivingEntity && this !is Player) EntityDeathEvent(this).post()
    }
}

private object HurtDriver : EntityDataDriver<ClientboundHurtAnimationPacket, Entity, Unit>() {

    override fun ClientboundHurtAnimationPacket.target(level: ClientLevel): Entity? = level.getEntity(id())

    override fun Entity.before(packet: ClientboundHurtAnimationPacket) = Unit

    override fun Entity.after(packet: ClientboundHurtAnimationPacket, before: Unit) {
        EntityHurtEvent(this, DamageSourceCompat.generic, 0.0f).post()
    }
}

private object DamageDriver : EntityDataDriver<ClientboundDamageEventPacket, Entity, Unit>() {

    override fun ClientboundDamageEventPacket.target(level: ClientLevel): Entity? = level.getEntity(entityId())

    override fun Entity.before(packet: ClientboundDamageEventPacket) = Unit

    override fun Entity.after(packet: ClientboundDamageEventPacket, before: Unit) {
        EntityDamageEvent(this, packet.getSource(level())).post()
    }
}
