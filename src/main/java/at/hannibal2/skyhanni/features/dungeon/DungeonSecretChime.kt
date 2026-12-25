package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.jsonobjects.repo.ItemsJson
import at.hannibal2.skyhanni.events.MobEvent
import at.hannibal2.skyhanni.events.PlaySoundEvent
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.dungeon.DungeonBlockClickEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.SoundUtils
import at.hannibal2.skyhanni.utils.SoundUtils.playSound
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import net.minecraft.world.entity.item.ItemEntity

@SkyHanniModule
object DungeonSecretChime {
    private val config get() = SkyHanniMod.feature.dungeon.secretChime
    private var dungeonSecretItems = emptySet<NeuInternalName>()

    @HandleEvent
    private fun onDungeonClickedBlock(event: DungeonBlockClickEvent) {
        if (!isEnabled()) return
        if (DungeonApi.inWaterRoom && event.blockType == LEVER) return

        when (event.blockType) {
            CHEST,
            TRAPPED_CHEST,
            LEVER,
            WITHER_ESSENCE,
            -> playSound()
        }
    }

    @HandleEvent
    private fun onMobDeSpawn(event: MobEvent.DeSpawn.SkyblockMob) {
        if (isEnabled() && event.mob.name == "Dungeon Secret Bat") {
            playSound()
        }
    }

    // An item entity leaving the world means the player picked it up
    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ItemEntity>) {
        if (!isEnabled()) return
        val itemName = event.entity.item.hoverName.formattedTextCompatLeadingWhiteLessResets()
        if (NeuInternalName.fromItemName(itemName) in dungeonSecretItems) {
            playSound()
        }
    }

    @HandleEvent
    private fun onPlaySound(event: PlaySoundEvent) {
        with(config.muteSecretSound) {
            if (!muteChestSound && !muteLeverSound) return
            if (muteChestSound && event.isChestSound()) event.cancel()
            if (muteLeverSound && event.isLeverSound()) event.cancel()
        }
    }

    private fun PlaySoundEvent.isChestSound(): Boolean {
        return when (soundName) {
            "block.chest.open" -> volume == 0.5f
            "block.note_block.harp" ->
                volume == 1f && pitch in setOf(0.7936508f, 0.8888889f, 1f, 1.0952381f, 1.1904762f)

            else -> false
        }
    }

    private fun PlaySoundEvent.isLeverSound(): Boolean {
        return when (soundName) {
            "block.anvil.break" -> volume == 1f && pitch == 1.6984127f
            "block.lever.click" -> volume in setOf(1f, 2f) && pitch == 0.4920635f
            else -> false
        }
    }

    @HandleEvent
    private private suspend fun onRepoReload(event: RepositoryReloadEvent) {
        val data = event.getConstant<ItemsJson>("Items")
        dungeonSecretItems = data.dungeonSecretItems
    }

    private fun isEnabled() = DungeonApi.inDungeon() && !DungeonApi.inBossRoom && config.enabled

    @JvmStatic
    fun playSound() {
        with(config) {
            SoundUtils.createSound(soundName, soundPitch, 100f, isWarning = true).playSound()
        }
    }
}
