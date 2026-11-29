package at.hannibal2.skyhanni.data.entity

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.entity.EntityRenderCheckEvent
import at.hannibal2.skyhanni.events.entity.transparency.EntityTransparencyFeatureActiveEvent
import at.hannibal2.skyhanni.events.entity.transparency.EntityTransparencyTickEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.associateNotNull
import at.hannibal2.skyhanni.utils.collection.TimeLimitedValue
import net.minecraft.world.entity.LivingEntity
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object EntityTransparencyManager {

    private var alphas = emptyMap<LivingEntity, Int>()
    private val active = TimeLimitedValue(1.seconds) {
        EntityTransparencyFeatureActiveEvent().apply { post() }.isActive
    }

    /** Transient per-render-call overrides for holographic entities. */
    private val entityTransparencyOverrides = mutableMapOf<LivingEntity, Int>()

    @HandleEvent(SkyHanniTickEvent::class, onlyOnSkyblock = true)
    private fun onTick() {
        if (active.get() != true) {
            alphas = emptyMap()
            return
        }
        alphas = EntityUtils.getEntitiesNearby<LivingEntity>(80.0).associateNotNull { entity ->
            EntityTransparencyTickEvent(entity).apply { post() }.newTransparency
                ?.takeIf { it < 100 }
                ?.let { entity to it * 255 / 100 }
        }
    }

    @HandleEvent
    private fun onWorldChange() {
        alphas = emptyMap()
    }

    @HandleEvent
    private fun onCheckRender(event: EntityRenderCheckEvent<LivingEntity>) {
        if ((alphas[event.entity] ?: return) <= 0) event.cancel()
    }

    fun getAlpha(entity: LivingEntity): Int? = entityTransparencyOverrides[entity] ?: alphas[entity]

    /**
     * Transient transparency override for [entity] for the duration of [block],
     * so that the render mixin picks it up during a holographic entity submit call.
     * [opacity] is in the range 0–1
     */
    fun withHolographicTransparency(entity: LivingEntity, opacity: Float, block: () -> Unit) {
        entityTransparencyOverrides[entity] = (opacity * 255).toInt().coerceIn(0, 255)
        try {
            block()
        } finally {
            entityTransparencyOverrides.remove(entity)
        }
    }
}
