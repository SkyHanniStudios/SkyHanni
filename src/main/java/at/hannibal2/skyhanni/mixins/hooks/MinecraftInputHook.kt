package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.InteractClick
import at.hannibal2.skyhanni.data.InteractClickType
import at.hannibal2.skyhanni.events.BlockClickEvent
import at.hannibal2.skyhanni.events.ItemClickEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityClickEvent
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.toLorenzVec
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult

object MinecraftInputHook {
    @JvmStatic
    fun shouldCancelMouseRightClick(hitResult: HitResult?): Boolean =
        handleClick(
            hitResult,
            InteractClick.RIGHT_CLICK,
            INTERACT_AT,
        )

    @JvmStatic
    fun shouldCancelMouseLeftClick(hitResult: HitResult?): Boolean =
        handleClick(
            hitResult,
            InteractClick.LEFT_CLICK,
            ATTACK,
        )

    @JvmStatic
    fun shouldCancelContinuedBlockBreak(
        hitResult: HitResult?,
        currentBlockPos: BlockPos,
    ): Boolean {
        if (hitResult == null || hitResult.type != HitResult.Type.BLOCK) return false

        val position = (hitResult as BlockHitResult).blockPos

        if (currentBlockPos == position) return false

        val clickTypeInternal = InteractClickType.of(InteractClick.LEFT_CLICK)
        val itemInHand = InventoryUtils.getItemInHand()
        val clickCancelled = ItemClickEvent(clickTypeInternal, itemInHand).post().isCancelled

        return BlockClickEvent(
            clickTypeInternal,
            position.toLorenzVec(),
            InventoryUtils.getItemInHand(),
        ).also {
            if (clickCancelled) it.cancel()
        }.post().isCancelled
    }

    private fun handleClick(
        hitResult: HitResult?,
        clickType: InteractClick,
        entityAction: EntityClickEvent.ActionType,
    ): Boolean {
        if (hitResult == null) return false

        val itemInHand = InventoryUtils.getItemInHand()

        val internalClickType = InteractClickType.of(clickType)
        val clickCancelled = ItemClickEvent(internalClickType, itemInHand).post().isCancelled

        return when (hitResult.type) {
            HitResult.Type.MISS -> clickCancelled

            HitResult.Type.BLOCK -> {
                val pos = (hitResult as BlockHitResult).blockPos
                BlockClickEvent(
                    internalClickType,
                    pos.toLorenzVec(),
                    itemInHand,
                ).also {
                    if (clickCancelled) it.cancel()
                }.post().isCancelled
            }

            HitResult.Type.ENTITY -> {
                EntityClickEvent(
                    internalClickType,
                    entityAction,
                    (hitResult as EntityHitResult).entity,
                    itemInHand,
                ).also {
                    if (clickCancelled) it.cancel()
                }.post().isCancelled
            }
        }
    }
}
