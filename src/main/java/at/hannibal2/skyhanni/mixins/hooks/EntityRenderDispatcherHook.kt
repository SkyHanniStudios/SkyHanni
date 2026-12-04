package at.hannibal2.skyhanni.mixins.hooks

import net.minecraft.client.renderer.entity.state.EntityRenderState

private var savedEntityRenderState: EntityRenderState? = null

fun setEntityRenderState(state: EntityRenderState?) {
    if (state == null) return
    savedEntityRenderState = state
}

fun getEntityRenderState(): EntityRenderState? = savedEntityRenderState

fun clearEntityRenderState() {
    savedEntityRenderState = null
}
