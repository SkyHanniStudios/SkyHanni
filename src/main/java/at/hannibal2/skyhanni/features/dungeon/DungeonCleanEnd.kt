package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.hypixel.chat.event.SystemMessageEvent
import at.hannibal2.skyhanni.events.DamageIndicatorFinalBossEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.update.EntityHealthUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.compat.MinecraftCompat.isLocalPlayer
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.client.player.RemotePlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.Guardian

@SkyHanniModule
object DungeonCleanEnd {

    private val config get() = SkyHanniMod.feature.dungeon.cleanEnd

    /**
     * WRAPPED-REGEX-TEST: "                Master Mode The Catacombs - Floor III"
     * WRAPPED-REGEX-TEST: "                        The Catacombs - Floor VI"
     * WRAPPED-REGEX-TEST: "                Master Mode The Catacombs - Floor II"
     */
    private val catacombsPattern by RepoPattern.pattern(
        "dungeon.end.chests.spawned.colorless",
        " *(?:Master Mode )?The Catacombs - Floor .*",
    )

    private var bossDone = false
    private var chestsSpawned = false
    private var lastBossId: Int = -1

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onSystemMessage(event: SystemMessageEvent.Allow) {
        if (!config.enabled) return

        val message = event.cleanMessage

        catacombsPattern.matchMatcher(message) {
            chestsSpawned = true
        }
    }

    private fun shouldBlock(): Boolean {
        if (!config.enabled) return false

        if (!bossDone) return false

        return true
    }

    @HandleEvent
    private fun onWorldChange() {
        bossDone = false
        chestsSpawned = false
        lastBossId = -1
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onBossDead(event: DamageIndicatorFinalBossEvent) {
        if (bossDone) return

        if (lastBossId == -1) {
            lastBossId = event.id
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onEntityHealthUpdate(event: EntityHealthUpdateEvent) {
        if (!config.enabled) return
        if (bossDone) return
        if (lastBossId == -1) return
        if (event.entity.id != lastBossId) return

        if (event.health <= 0.5) {
            val dungeonFloor = DungeonApi.dungeonFloor
            ChatUtils.chat("§eFloor $dungeonFloor done!", false)
            bossDone = true
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onCheckRender(event: EntityRenderCheckEvent<Entity>) {
        if (!shouldBlock()) return

        val entity = event.entity

        if (entity.isLocalPlayer) return

        if (config.f3IgnoreGuardians &&
            DungeonApi.isOneOf("F3", "M3") &&
            entity is Guardian &&
            entity.id != lastBossId &&
            PlayerUtils.isSneaking()
        ) {
            return
        }

        if (chestsSpawned && ((entity is ArmorStand && !entity.hasCustomName()) || entity is RemotePlayer)) {
            return
        }

        event.cancel()
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onParticle(event: ParticleEvent) {
        if (shouldBlock()) {
            event.cancel()
        }
    }

    @HandleEvent(onlyOnIsland = IslandType.CATACOMBS)
    private fun onPlaySound(event: PlaySoundEvent) {
        if (shouldBlock() && !chestsSpawned && event.soundName.startsWith("block.note_block.")) {
            event.cancel()
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(3, "dungeon.cleanEndToggle", "dungeon.cleanEnd.enabled")
        event.move(3, "dungeon.cleanEndF3IgnoreGuardians", "dungeon.cleanEnd.F3IgnoreGuardians")
        event.move(75, "dungeon.cleanEnd.F3IgnoreGuardians", "dungeon.cleanEnd.f3IgnoreGuardians")
    }
}
