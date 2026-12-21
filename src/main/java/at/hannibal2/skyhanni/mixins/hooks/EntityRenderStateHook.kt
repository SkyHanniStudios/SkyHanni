package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.EntityData
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity

object EntityRenderStateHook {

    @JvmStatic
    fun extract(entity: Entity, state: EntityRenderState) {
        if (SkyBlockUtils.inSkyBlock) state.scoreText = state.scoreText?.let { EntityData.getHealthDisplay(entity, it) }
    }

    @JvmStatic
    fun extractLiving(entity: LivingEntity, state: EntityRenderState) {
        EntityTransparencyHook.extractAlpha(entity, state)
        HideArmorHook.extract(entity, state)
    }
}
