package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.data.ElectionApi.derpy
import at.hannibal2.skyhanni.events.entity.EntityHealthRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityMaxHealthUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.baseMaxHealth
import at.hannibal2.skyhanni.utils.collection.TimeLimitedCache
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object EntityData {

    private val maxHealthMap = mutableMapOf<Int, Int>()
    private val nametagCache = TimeLimitedCache<Entity, Component>(50.milliseconds, useWeakKeys = true)
    private val healthDisplayCache = TimeLimitedCache<Entity, Pair<Component, Component>>(50.milliseconds, useWeakKeys = true)
    private val lastVisibilityCheck = TimeLimitedCache<Entity, Boolean>(200.milliseconds, useWeakKeys = true)

    // TODO replace with packet detection
    @OptIn(AllEntitiesGetter::class, PollingHandler::class)
    @HandleEvent
    private fun onTick() {
        for (entity in EntityUtils.getEntities<LivingEntity>()) { // this completely ignores the ignored entities list?
            val maxHealth = entity.baseMaxHealth
            val id = entity.id
            val oldMaxHealth = maxHealthMap.getOrDefault(id, -1)
            if (oldMaxHealth != maxHealth) {
                maxHealthMap[id] = maxHealth
                EntityMaxHealthUpdateEvent(entity, maxHealth.derpy()).post()
            }
        }
    }

    @HandleEvent
    fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<LivingEntity>) {
        maxHealthMap -= event.entity.id
    }

    @HandleEvent
    fun onWorldChange() {
        maxHealthMap.clear()
    }

    @HandleEvent
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<Entity>) {
        invalidate(event.entity)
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
