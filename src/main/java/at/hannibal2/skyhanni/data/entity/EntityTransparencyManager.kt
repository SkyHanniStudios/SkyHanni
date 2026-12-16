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

    fun getAlpha(entity: LivingEntity): Int? = alphas[entity]
}
