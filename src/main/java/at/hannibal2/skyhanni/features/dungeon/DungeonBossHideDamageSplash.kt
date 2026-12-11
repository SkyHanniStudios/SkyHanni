package at.hannibal2.skyhanni.features.dungeon

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.features.combat.damageindicator.DamageIndicatorManager
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object DungeonBossHideDamageSplash {

    @HandleEvent(priority = HandleEvent.HIGH, onlyOnIsland = IslandType.CATACOMBS)
    private fun onCheckRender(event: EntityRenderCheckEvent<ArmorStand>) {
        if (!SkyHanniMod.feature.dungeon.damageSplashBoss) return
        if (!DungeonApi.inBossRoom) return

        if (DamageIndicatorManager.isDamageSplash(event.entity)) {
            event.cancel()
        }
    }
}
