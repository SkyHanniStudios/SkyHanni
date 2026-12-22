package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.EntityData
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.world.entity.Entity

object EntityRenderStateHook {

    @JvmStatic
    fun onExtractRenderState(entity: Entity, state: EntityRenderState) {
        state.`skyhanni$setEntity`(entity)
        EntityTransparencyHook.extractAlpha(entity, state)
        if (SkyBlockUtils.inSkyBlock) state.scoreText = state.scoreText?.let { EntityData.getHealthDisplay(entity, it) }
    }
}
