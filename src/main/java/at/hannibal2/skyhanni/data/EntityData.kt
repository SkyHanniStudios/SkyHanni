package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.ElectionApi.derpy
import at.hannibal2.skyhanni.events.CheckRenderEntityEvent
import at.hannibal2.skyhanni.events.entity.EntityHealthRenderEvent
import at.hannibal2.skyhanni.events.entity.EntityNameTagRenderEvent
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
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object EntityData {

    private val nametagCache = TimeLimitedCache<UUID, Component>(50.milliseconds)
    private val healthDisplayCache = TimeLimitedCache<Pair<UUID, Component>, Component>(50.milliseconds)
    private val lastVisibilityCheck = TimeLimitedCache<Int, Boolean>(200.milliseconds)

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
    fun getDisplayName(entity: Entity, oldValue: Component): Component {
        return postRenderNametag(entity, oldValue)
    }

    @JvmStatic
    fun despawnEntity(entity: Entity) {
        EntityLeaveWorldEvent(entity).post()
    }

    private fun postRenderNametag(entity: Entity, chatComponent: Component) = nametagCache.getOrPut(entity.uuid) {
        val event = EntityNameTagRenderEvent(entity, chatComponent)
        event.post()
        event.chatComponent
    }

    @JvmStatic
    fun getHealthDisplay(entity: Entity, text: Component) = healthDisplayCache.getOrPut(entity.uuid to text) {
        EntityHealthRenderEvent(entity, text).apply { post() }.text
    }

    @JvmStatic
    fun shouldRender(entity: Entity, camX: Double, camY: Double, camZ: Double): Boolean {
        if (GlobalRender.renderDisabled) return true
        lastVisibilityCheck[entity.id]?.let { result ->
            return result
        }
        val result = !CheckRenderEntityEvent(entity, camX, camY, camZ).post().isCancelled
        lastVisibilityCheck[entity.id] = result
        return result
    }

    @JvmStatic
    fun onDisplayRenderStateUpdate(display: Display) {
        lastVisibilityCheck.remove(display.id)
    }
}
