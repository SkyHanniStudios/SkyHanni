package at.hannibal2.skyhanni.mixins.hooks

import net.minecraft.client.renderer.entity.state.EntityRenderState

object EntityRenderDispatcherHook {

    private var savedEntityRenderState: EntityRenderState? = null

    @JvmStatic
    fun setEntityRenderState(state: EntityRenderState?) {
        if (state == null) return
        savedEntityRenderState = state
    }

    fun getEntityRenderState(): EntityRenderState? = savedEntityRenderState

    @JvmStatic
    fun clearEntityRenderState() {
        savedEntityRenderState = null
    }
}
