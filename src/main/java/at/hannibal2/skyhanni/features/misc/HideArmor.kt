package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.config.features.misc.HideArmorConfig
import at.hannibal2.skyhanni.config.features.misc.HideArmorConfig.ModeEntry
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.isNpc
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.player.Player

@SkyHanniModule
object HideArmor {

    internal val config: HideArmorConfig get() = SkyHanniMod.feature.misc.hideArmor

    fun shouldHideArmor(entity: Player): Boolean {
        if (!SkyBlockUtils.inSkyBlock) return false
        if (entity.activeEffects.any { it.effect == MobEffects.INVISIBILITY }) return false
        if (entity.isNpc()) return false

        return when (config.mode) {
            ModeEntry.ALL -> true

            ModeEntry.OWN -> entity is LocalPlayer
            ModeEntry.OTHERS -> entity !is LocalPlayer

            else -> false
        }
    }

    @HandleEvent
    private fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(91, "misc.hideArmor2", "misc.hideArmor")
    }
}
