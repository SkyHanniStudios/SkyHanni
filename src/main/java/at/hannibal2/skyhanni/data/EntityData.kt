package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ElectionApi.derpy
import at.hannibal2.skyhanni.events.entity.EntityHealthRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityAttributeUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityMaxHealthUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.baseMaxHealth
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attributes
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object EntityData {

    private val nametagCache = TimeLimitedCache<Entity, Component>(50.milliseconds, useWeakKeys = true)
    private val healthDisplayCache = TimeLimitedCache<Entity, Pair<Component, Component>>(50.milliseconds, useWeakKeys = true)
    private val lastVisibilityCheck = TimeLimitedCache<Entity, Boolean>(200.milliseconds, useWeakKeys = true)

    @HandleEvent
    private fun onEntityAttributeUpdate(event: EntityAttributeUpdateEvent<LivingEntity>) {
        val entity = event.entity
        val attribute = event.attribute
        if (attribute.`is`(Attributes.MAX_HEALTH)) {
            val maxHealth = entity.baseMaxHealth
            EntityMaxHealthUpdateEvent(entity, maxHealth.derpy()).post()
        }
    }

    @JvmStatic
    fun getDisplayName(entity: Entity, oldValue: Component): Component = nametagCache.getOrPut(entity) {
        EntityNameTagRenderEvent(entity, oldValue).apply { post() }.chatComponent
    }

    @JvmStatic
    fun despawnEntity(entity: Entity) {
        EntityLeaveWorldEvent(entity).post()
    }

    @JvmStatic
    fun getHealthDisplay(entity: Entity, text: Component): Component {
        healthDisplayCache[entity]?.takeIf { it.first == text }?.let { return it.second }
        val result = EntityHealthRenderEvent(entity, text).apply { post() }.text
        healthDisplayCache[entity] = text to result
        return result
    }

    @JvmStatic
    fun shouldRender(entity: Entity, camX: Double, camY: Double, camZ: Double): Boolean {
        if (GlobalRender.renderDisabled) return true
        return lastVisibilityCheck.getOrPut(entity) {
            !EntityRenderCheckEvent(entity, camX, camY, camZ).post().isCancelled
        }
    }

    @JvmStatic
    fun onDisplayRenderStateUpdate(display: Display) {
        invalidate(display)
    }

    private fun invalidate(entity: Entity) {
        nametagCache.remove(entity)
        healthDisplayCache.remove(entity)
        lastVisibilityCheck.remove(entity)
    }
}
