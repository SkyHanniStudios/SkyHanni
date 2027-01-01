package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.features.misc.HideArmor
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey
import net.minecraft.client.renderer.entity.state.EntityRenderState
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.player.Player

object HideArmorHook {

    private val hideArmorKey = RenderStateDataKey.create<Boolean> { "skyhanni:hide_armor" }

    @JvmStatic
    fun extract(entity: Entity, state: EntityRenderState) {
        val hide = entity is Player && HideArmor.shouldHideArmor(entity)
        if (hide || state.getData(hideArmorKey) != null) state.setData(hideArmorKey, true.takeIf { hide })
    }

    @JvmStatic
    fun shouldHideArmor(state: EntityRenderState): Boolean = state.getData(hideArmorKey) == true

    @JvmStatic
    fun shouldHideSlot(state: EntityRenderState, slot: EquipmentSlot) =
        shouldHideArmor(state) && !(HideArmor.config.onlyHelmet && slot != EquipmentSlot.HEAD)
}
