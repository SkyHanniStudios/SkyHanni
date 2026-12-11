package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import net.minecraft.world.entity.ExperienceOrb

@SkyHanniModule
object ExpOrbsOnGroundHider {

    @HandleEvent(onlyOnSkyblock = true)
    fun onCheckRender(event: EntityRenderCheckEvent<ExperienceOrb>) {
        if (!SkyHanniMod.feature.misc.hideExpBottles) return
        event.cancel()
    }
}
