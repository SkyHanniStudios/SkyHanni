package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.GlobalRender
import at.hannibal2.skyhanni.events.RenderEntityOutlineEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils.hasVisibleEquipment
import com.mojang.blaze3d.systems.RenderSystem
import net.azureaaron.renderchest.api.CustomGlowCallback
import net.azureaaron.renderchest.api.GlowConstants
import net.minecraft.util.ARGB
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import java.awt.Color

@SkyHanniModule
object RenderLivingEntityHelper {
    private data class EntityGlowData(val rgb: Int, val isPinned: Boolean, val condition: () -> Boolean)

    // Must be only accessed from the render thread, will throw otherwise.
    private val entityGlowMap = mutableMapOf<Int, EntityGlowData>()
        get() {
            RenderSystem.assertOnRenderThread()
            return field
        }

    private var currentGlowEvent: RenderEntityOutlineEvent? = null

    init {
        CustomGlowCallback.EVENT.register { entity, _ ->
            // Minecraft already renders all glow as opaque, and non-opaque values are reserved by Render Chest.
            getEntityGlowColor(entity)?.let(ARGB::opaque) ?: GlowConstants.NO_GLOW
        }
    }

    @JvmStatic
    fun postNoXrayOutlineEvent() {
        val event = RenderEntityOutlineEvent()
        currentGlowEvent = event
        event.post()
    }

    fun getEntityGlowColor(entity: Entity): Int? {
        if (GlobalRender.renderDisabled) return null
        if (entity is LivingEntity) {
            if (entity.isInvisible && !entity.hasVisibleEquipment()) return null
            getLivingEntityGlowColor(entity)?.let { return it }
        }
        return getEntityGlowEventColor(entity)
    }

    private fun getEntityGlowEventColor(entity: Entity): Int? =
        currentGlowEvent?.entitiesToOutline?.get(entity)

    private fun getLivingEntityGlowColor(entity: LivingEntity): Int? {
        val entityGlowData = entityGlowMap[entity.id] ?: return null
        if (!entityGlowData.condition()) return null
        return entityGlowData.rgb
    }

    @HandleEvent
    private fun onWorldChange() {
        entityGlowMap.clear()
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<LivingEntity>) {
        entityGlowMap.remove(event.entity.id)
    }

    private fun hasPinnedColor(entityId: Int): Boolean {
        val entityGlowData = entityGlowMap[entityId] ?: return false
        return entityGlowData.isPinned && entityGlowData.condition()
    }

    fun <T : LivingEntity> removeEntityColor(entity: T) {
        val entityId = entity.id
        DelayedRun.runOrNextTick {
            if (!hasPinnedColor(entityId)) entityGlowMap.remove(entityId)
        }
    }

    fun <T : LivingEntity> setEntityColor(entity: T, color: Color, isPinned: Boolean = false, condition: () -> Boolean) {
        val rgb = color.rgb.takeUnless { it == 0 } ?: return
        val entityId = entity.id
        DelayedRun.runOrNextTick {
            if (isPinned || !hasPinnedColor(entityId)) entityGlowMap[entityId] = EntityGlowData(rgb, isPinned, condition)
        }
    }
}
