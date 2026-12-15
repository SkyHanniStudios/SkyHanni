package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.SlayerApi
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.data.mob.Mob.Companion.belongsToPlayer
import at.hannibal2.skyhanni.data.mob.MobCategory
import at.hannibal2.skyhanni.data.mob.MobFilter.isDisplayNpc
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityClickEvent
import at.hannibal2.skyhanni.events.entity.transparency.EntityTransparencyFeatureActiveEvent
import at.hannibal2.skyhanni.events.entity.transparency.EntityTransparencyTickEvent
import at.hannibal2.skyhanni.features.misc.CarryTracker
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.MobUtils.mob
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat.isLocalPlayer
import net.minecraft.world.entity.LivingEntity

@SkyHanniModule
object ActiveBossTransparency {

    private val config get() = SlayerApi.config.activeBossTransparency

    private var lastClickedMob: Mob? = null
    private var lastHitCarrierBoss = false

    @HandleEvent
    private fun onEntityTransparencyFeatureActive(event: EntityTransparencyFeatureActiveEvent) {
        event.setActive(isActive())
    }

    @HandleEvent
    private fun onSkyblockMobDeSpawn(event: MobEvent.DeSpawn.SkyblockMob) {
        if (lastClickedMob == event.mob) {
            lastClickedMob = null
            lastHitCarrierBoss = false
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityClick(event: EntityClickEvent) {
        if (event.action != EntityClickEvent.ActionType.ATTACK) return
        val mob = event.entity.mob ?: return

        lastClickedMob = mob
        lastHitCarrierBoss = CarryTracker.isCustomer(mob.ownerNameOrEmpty)
    }

    @HandleEvent
    private fun onEntityTransparencyTick(event: EntityTransparencyTickEvent<LivingEntity>) {
        if (!isActive()) return
        val entity = event.entity

        // always show yourself
        if (entity.isLocalPlayer) return

        // always show npcs, they are static
        if (entity.isDisplayNpc()) return

        entity.mob?.let { mob ->

            // always show last clicked mob
            if (mob == lastClickedMob) return

            val category = mob.category
            if (category == MobCategory.SLAYER) {
                // hide own slayer boss
                if (mob.belongsToPlayer()) return

                // hide carry boss
                if (CarryTracker.isCustomer(mob.ownerNameOrEmpty)) return

            }

            // maybe also hide other players
            if (category == MobCategory.PLAYER) {
                // always show current slayer carry customers
                if (CarryTracker.isCustomer(mob.name)) return

                if (!config.applyToPlayers) return
            }
            if (category == MobCategory.PLAYER && !config.applyToPlayers) return
        }

        event.newTransparency = config.transparencyLevel.coerceIn(15, 70)
    }

    private fun isActive() = config.enabled && (SlayerApi.isInBossFight() || lastHitCarrierBoss)
}
