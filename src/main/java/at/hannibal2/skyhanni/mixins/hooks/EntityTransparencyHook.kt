package at.hannibal2.skyhanni.mixins.hooks

import at.hannibal2.skyhanni.data.entity.EntityTransparencyManager
import net.minecraft.util.ARGB
import net.minecraft.world.entity.LivingEntity

object EntityTransparencyHook {

    private val currentAlpha get() = (getEntity() as? LivingEntity)?.let(EntityTransparencyManager::getAlpha)

    @JvmStatic
    fun applyAlpha(argb: Int): Int = currentAlpha?.let { ARGB.color(minOf(ARGB.alpha(argb), it), argb) } ?: argb

    @JvmStatic
    fun isTranslucent(): Boolean = currentAlpha != null
}
