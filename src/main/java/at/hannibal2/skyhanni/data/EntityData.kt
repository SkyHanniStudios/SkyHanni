package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ElectionApi.derpy
import at.hannibal2.skyhanni.events.entity.EntityHealthRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityAttributeUpdateEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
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

    private val maxHealthMap = mutableMapOf<Int, Int>()
    private val maxHealthDirty = mutableSetOf<LivingEntity>()
    private val nametagCache = TimeLimitedCache<Entity, Component>(50.milliseconds, useWeakKeys = true)
    private val healthDisplayCache = TimeLimitedCache<Entity, Pair<Component, Component>>(50.milliseconds, useWeakKeys = true)
    private val lastVisibilityCheck = TimeLimitedCache<Entity, Boolean>(200.milliseconds, useWeakKeys = true)

    @HandleEvent
    private fun onTick() = maxHealthDirty.toList().also { maxHealthDirty.clear() }.forEach { entity ->
        val maxHealth = entity.baseMaxHealth
        if (maxHealthMap.put(entity.id, maxHealth) != maxHealth) EntityMaxHealthUpdateEvent(entity, maxHealth.derpy()).post()
    }

    @HandleEvent
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<LivingEntity>) {
        maxHealthDirty += event.entity
    }

    @HandleEvent
    private fun onEntityAttributeUpdate(event: EntityAttributeUpdateEvent<LivingEntity>) {
        if (event.attribute.`is`(Attributes.MAX_HEALTH)) maxHealthDirty += event.entity
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<LivingEntity>) {
        maxHealthMap -= event.entity.id
        maxHealthDirty -= event.entity
    }

    @HandleEvent
    private fun onWorldChange() {
        maxHealthMap.clear()
        maxHealthDirty.clear()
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
    fun getHealthDisplay(entity: Entity, text: Component): Component = healthDisplayCache[entity]?.takeIf {
        it.first == text
    }?.second ?: EntityHealthRenderEvent(entity, text).apply { post() }.text.also {
        healthDisplayCache[entity] = text to it
    }

    @PublishedApi
    internal data class EntityCamState(val entity: Entity, val camX: Double, val camY: Double, val camZ: Double)

    @PublishedApi
    @JvmStatic
    internal fun EntityCamState.shouldRender(): Boolean = GlobalRender.renderDisabled ||
        lastVisibilityCheck.getOrPut(entity) {
            !EntityRenderCheckEvent(entity, camX, camY, camZ).post().isCancelled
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
