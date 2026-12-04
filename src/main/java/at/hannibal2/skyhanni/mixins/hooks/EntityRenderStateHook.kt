package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.EntityData
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.world.entity.Entity

object EntityRenderStateHook {

    @JvmStatic
    fun extract(entity: Entity, state: EntityRenderState) {
        EntityTransparencyHook.extract(entity, state)
        HideArmorHook.extract(entity, state)
        if (SkyBlockUtils.inSkyBlock) state.scoreText = state.scoreText?.let { EntityData.getHealthDisplay(entity, it) }
    }
}
