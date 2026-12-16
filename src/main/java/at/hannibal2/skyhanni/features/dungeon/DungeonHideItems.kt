package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.EntityMovementData
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.CheckRenderEntityEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.EntityUtils.holdingSkullTexture
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.compat.EntityCompat.getStandHelmet
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLessResets
import at.hannibal2.skyhanni.utils.getLorenzVec
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.item.ItemEntity
import kotlin.time.Duration.Companion.milliseconds


@SkyHanniModule
object DungeonHideItems {

    private val config get() = SkyHanniMod.feature.dungeon.objectHider

    private val hideParticles = mutableMapOf<ArmorStand, SimpleTimeMark>()
    private val movingSkeletonSkulls = mutableMapOf<ArmorStand, SimpleTimeMark>()

    private val SOUL_WEAVER_HIDER by SkullTextureHolder.texture("DUNGEONS_SOUL_WEAVER")
    private val BLESSING_TEXTURE by SkullTextureHolder.texture("DUNGEONS_BLESSING")
    private val REVIVE_STONE_TEXTURE by SkullTextureHolder.texture("DUNGEONS_REVIVE_STONE")
    private val PREMIUM_FLESH_TEXTURE by SkullTextureHolder.texture("DUNGEONS_PREMIUM_FLESH")
    private val ABILITY_ORB_TEXTURE by SkullTextureHolder.texture("DUNGEONS_ABILITY_ORB")
    private val SUPPORT_ORB_TEXTURE by SkullTextureHolder.texture("DUNGEONS_SUPPORT_ORB")
    private val DAMAGE_ORB_TEXTURE by SkullTextureHolder.texture("DUNGEONS_DAMAGE_ORB")
    private val HEALER_FAIRY_TEXTURE by SkullTextureHolder.texture("DUNGEONS_HEALER_FAIRY")

    private fun String?.matchesTexture(texture: String?) = texture != null && this == texture

    private fun isSkeletonSkull(entity: ArmorStand): Boolean = entity.getStandHelmet()?.cleanName == "Skeleton Skull"

    @Suppress("CyclomaticComplexMethod")
    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onCheckRenderEntity(event: CheckRenderEntityEvent<Entity>) {
        val entity = event.entity

        if (entity is ItemEntity) {
            val stack = entity.item
            if (config.hideReviveStone && stack.cleanName == "Revive Stone") {
                event.cancel()
            }

            if (config.hideJournalEntry && stack.cleanName == "Journal Entry") {
                event.cancel()
            }
        }

        if (entity !is ArmorStand) return

        val head = entity.getStandHelmet()
        val skullTexture = head?.getSkullTexture()
        if (config.hideSuperboomTNT) {
            if (entity.name.formattedTextCompatLessResets().startsWith("§9Superboom TNT")) {
                event.cancel()
            }

            if (head != null && head.cleanName == "Superboom TNT") {
                event.cancel()
                hideParticles[entity] = SimpleTimeMark.now()
            }
        }

        if (config.hideBlessing) {
            if (entity.name.formattedTextCompatLessResets().startsWith("§dBlessing of ")) {
                event.cancel()
            }

            if (skullTexture.matchesTexture(BLESSING_TEXTURE)) {
                event.cancel()
            }
        }

        if (config.hideReviveStone) {
            if (entity.name.formattedTextCompatLessResets() == "§6Revive Stone") {
                event.cancel()
            }

            if (skullTexture.matchesTexture(REVIVE_STONE_TEXTURE)) {
                event.cancel()
                hideParticles[entity] = SimpleTimeMark.now()
            }
        }

        if (config.hidePremiumFlesh) {
            if (entity.name.formattedTextCompatLessResets() == "§9Premium Flesh") {
                event.cancel()
                hideParticles[entity] = SimpleTimeMark.now()
            }

            if (skullTexture.matchesTexture(PREMIUM_FLESH_TEXTURE)) {
                event.cancel()
            }
        }

        if (isSkeletonSkull(entity)) {
            EntityMovementData.addToTrack(entity)
            if (config.hideSkeletonSkull) {
                val lastMove = movingSkeletonSkulls[entity] ?: SimpleTimeMark.farPast()
                if (lastMove.passedSince() < 100.milliseconds) return
                event.cancel()
            }
        }

        if (config.hideHealerOrbs) {
            when {
                entity.name.formattedTextCompatLessResets().startsWith("§c§lDAMAGE §e") -> event.cancel()
                entity.name.formattedTextCompatLessResets().startsWith("§c§lABILITY DAMAGE §e") -> event.cancel()
                entity.name.formattedTextCompatLessResets().startsWith("§a§lDEFENSE §e") -> event.cancel()
            }

            if (
                skullTexture.matchesTexture(ABILITY_ORB_TEXTURE) ||
                skullTexture.matchesTexture(SUPPORT_ORB_TEXTURE) ||
                skullTexture.matchesTexture(DAMAGE_ORB_TEXTURE)
            ) {
                event.cancel()
                hideParticles[entity] = SimpleTimeMark.now()
                return
            }
        }

        if (config.hideHealerFairy) {
            if (entity.holdingSkullTexture(HEALER_FAIRY_TEXTURE)) {
                event.cancel()
                return
            }
        }

        if (config.hideSoulweaverSkulls) {
            if (skullTexture.matchesTexture(SOUL_WEAVER_HIDER)) {
                event.cancel()
                return
            }
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onParticle(event: ParticleEvent) {
        if (!config.hideSuperboomTNT && !config.hideReviveStone) return

        val packetLocation = event.location
        for (armorStand in hideParticles.filterValues { it.passedSince() < 100.milliseconds }.keys) {
            val distance = packetLocation.distance(armorStand.getLorenzVec())
            if (distance < 2) {
                if (event.type == ParticleTypes.FIREWORK) {
                    event.cancel()
                }
                if (event.type == ParticleTypes.DUST) {
                    event.cancel()
                }
            }
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onArmorStandMove(event: EntityMoveEvent<ArmorStand>) {
        val entity = event.entity

        if (isSkeletonSkull(entity)) {
            movingSkeletonSkulls[entity] = SimpleTimeMark.now()
            RenderLivingEntityHelper.setEntityColor(
                entity,
                LorenzColor.GOLD.toColor().addAlpha(60),
            ) { shouldColorMovingSkull(entity) }
        }
    }

    private fun shouldColorMovingSkull(entity: Entity) =
        SkyHanniMod.feature.dungeon.highlightSkeletonSkull &&
            movingSkeletonSkulls[entity]?.let {
                it.passedSince() < 200.milliseconds
            } ?: false

    @HandleEvent
    private fun onWorldChange() {
        hideParticles.clear()
        movingSkeletonSkulls.clear()
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "dungeon.hideSuperboomTNT", "dungeon.objectHider.hideSuperboomTNT")
        event.move(3, "dungeon.hideBlessing", "dungeon.objectHider.hideBlessing")
        event.move(3, "dungeon.hideReviveStone", "dungeon.objectHider.hideReviveStone")
        event.move(3, "dungeon.hidePremiumFlesh", "dungeon.objectHider.hidePremiumFlesh")
        event.move(3, "dungeon.hideJournalEntry", "dungeon.objectHider.hideJournalEntry")
        event.move(3, "dungeon.hideSkeletonSkull", "dungeon.objectHider.hideSkeletonSkull")
        event.move(3, "dungeon.hideHealerOrbs", "dungeon.objectHider.hideHealerOrbs")
        event.move(3, "dungeon.hideHealerFairy", "dungeon.objectHider.hideHealerFairy")
    }
}
