package at.hannibal2.skyhanni.features.fishing

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.DisplayEntityUtils.uniformScale
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.itemType
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawHitbox
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.exactLocation
import net.minecraft.world.entity.Display
import net.minecraft.world.item.Items
import net.minecraft.world.phys.AABB
import kotlin.math.roundToInt

@SkyHanniModule
object ExplodingLilyPad {
    private val config get() = SkyHanniMod.feature.fishing.explodingLilyPadsHelper

    private val anyEnabled get() = config.showSize || config.hitboxOutline.enabled

    // A Lily Pad explodes once its scale reaches >= 8.
    private const val MAX_SCALE = 8f

    // height to scale ratio of the interaction hitbox
    private const val HITBOX_HEIGHT_RATIO = 0.075

    private val lilyPads = mutableSetOf<Display.ItemDisplay>()

    @HandleEvent(onlyOnIsland = IslandType.LOTUS_ATOLL)
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<Display.ItemDisplay>) {
        lilyPads.add(event.entity)
    }

    @HandleEvent(onlyOnIsland = IslandType.LOTUS_ATOLL)
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<Display.ItemDisplay>) {
        lilyPads.remove(event.entity)
    }

    @HandleEvent
    private fun onWorldChange() {
        lilyPads.clear()
    }

    @HandleEvent(onlyOnIslands = [IslandType.LOTUS_ATOLL])
    private fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!anyEnabled) return
        for (lilyPad in lilyPads) {
            if (skipRender(lilyPad)) continue

            val pos = event.exactLocation(lilyPad)
            val size = lilyPad.lilyPadSize() ?: continue

            if (config.showSize) {
                val percent = (size / MAX_SCALE * 100).roundToInt().coerceIn(0, 100)
                val textRenderOffset = size * HITBOX_HEIGHT_RATIO / 2.0f
                event.drawString(
                    location = pos.up(0.1f + textRenderOffset),
                    text = "§l$percent%",
                    color = config.color.toColor(),
                    scale = config.textScale.toDouble() / 10,
                    yOffset = -7.0f,
                    backgroundColor = 0
                )
            }

            if (config.hitboxOutline.enabled) {
                event.drawHitbox(
                    boundingBox = lilyPadHitbox(pos, size),
                    color = config.hitboxOutline.color.toColor(),
                    lineWidth = config.hitboxOutline.lineWidth
                )
            }
        }
    }

    private fun skipRender(lilyPad: Display.ItemDisplay): Boolean {
        if (!lilyPad.isLilyPad()) return true // other item Displays i.e. Giant Sword Ability
        if (!lilyPad.isAlive) return true // merged into another Lily pad
        if (lilyPad.xRot != 0f) return true // exploding full lily pad
        return false
    }

    // get(1f) is the target of the growth animation, get(0f) would climb slowly, lagging behind
    private fun Display.ItemDisplay.lilyPadSize(): Float? = renderState()?.transformation?.get(1f)?.uniformScale

    private fun Display.ItemDisplay.isLilyPad() = itemStack.itemType == Items.LILY_PAD

    private fun lilyPadHitbox(pos: LorenzVec, size: Float): AABB {
        val halfWidth = size / 2.0
        val height = size * HITBOX_HEIGHT_RATIO
        return AABB(pos.x - halfWidth, pos.y, pos.z - halfWidth, pos.x + halfWidth, pos.y + height, pos.z + halfWidth)
    }
}
