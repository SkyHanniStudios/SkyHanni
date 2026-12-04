package at.hannibal2.skyhanni.features.combat.mobs

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.mob.Mob
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.entity.update.EntityHealthUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityMaxHealthUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.EntityUtils.getBlockInHand
import at.hannibal2.skyhanni.utils.EntityUtils.isCorrupted
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawLineToCrosshair
import net.minecraft.world.entity.monster.EnderMan
import net.minecraft.world.level.block.Blocks

@SkyHanniModule
object MobHighlight {

    private val config get() = SkyHanniMod.feature.combat.mobs
    private val arachneBossConfig get() = config.arachneSettings.boss
    private val arachneKeeperConfig get() = config.arachneSettings.keeper
    private var arachne: Mob? = null

    @HandleEvent
    fun onMobSpawn(event: MobEvent.Spawn.SkyblockMob) {
        val mob = event.mob
        val name = mob.name

        val (color, isEnabled) = when {
            name == "Boss Corleone" ->
                LorenzColor.DARK_PURPLE to config::corleoneHighlighter

            name == "Arachne's Keeper" ->
                LorenzColor.DARK_BLUE to arachneKeeperConfig::arachneKeeperHighlight

            name == "Arachne's Brood" ->
                LorenzColor.GOLD to arachneBossConfig::broodHighlight

            name == "Arachne" -> {
                arachne = mob
                LorenzColor.RED to arachneBossConfig::bossHighlight
            }

            mob.isRunic ->
                LorenzColor.LIGHT_PURPLE to config::runicMobHighlight

            else -> return
        }

        RenderLivingEntityHelper.setEntityColor(
            mob.baseEntity,
            color.toColor().addAlpha(127),
        ) { isEnabled() }
    }

    @HandleEvent
    fun onMobDespawn(event: MobEvent.DeSpawn.SkyblockMob) {
        if (arachne == event.mob) arachne = null
    }

    // TODO: change to use nametags instead
    // as this method does not work for mobs that spawn corrupted naturally
    @HandleEvent(onlyOnSkyblock = true)
    fun onEntityHealthUpdate(event: EntityHealthUpdateEvent) {
        if (!config.corruptedMobHighlight) return

        val entity = event.entity
        if (!entity.isCorrupted()) return

        RenderLivingEntityHelper.setEntityColor(
            entity,
            LorenzColor.DARK_PURPLE.toColor().addAlpha(127),
        ) { config.corruptedMobHighlight }
    }

    // Mob detection isn't used here to allow for highlighting Zealots from further away.
    @HandleEvent(onlyOnIsland = IslandType.THE_END)
    fun onEntityHealthUpdate(event: EntityMaxHealthUpdateEvent) {
        if (event.entity !is EnderMan) return

        val entity = event.entity

        val heldBlock = entity.getBlockInHand()?.block

        val (color, alpha, isEnabled) = when {
            heldBlock == Blocks.END_PORTAL_FRAME ->
                Triple(LorenzColor.DARK_RED, 50, config::specialZealotHighlighter)

            heldBlock == Blocks.ENDER_CHEST ->
                Triple(LorenzColor.GREEN, 127, config::chestZealotHighlighter)

            event.maxHealth.isZealotOrBruiserMaxHealth() ->
                Triple(LorenzColor.DARK_AQUA, 127, config::zealotBruiserHighlighter)

            else -> return
        }

        RenderLivingEntityHelper.setEntityColor(
            entity,
            color.toColor().addAlpha(alpha),
        ) { isEnabled() }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        val arachneLineConfig = arachneBossConfig.line
        if (!arachneLineConfig.showLine) return

        val arachne = arachne ?: return

        if (!arachne.canBeSeen(10)) return

        event.drawLineToCrosshair(
            arachne.centerCords,
            arachneLineConfig.color,
            arachneLineConfig.lineWidth,
            true,
        )
    }

    private fun Int.isZealotOrBruiserMaxHealth() = this == 13_000 || this == 65_000 ||
        this == 13_000 * 4 || this == 65_000 * 4 // runic
}
