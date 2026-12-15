package at.hannibal2.skyhanni.features.misc

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.CheckRenderEntityEvent
import at.hannibal2.skyhanni.events.ParticleEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.LocationUtils.distanceTo
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.collection.CollectionUtils
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object LesserOrbHider {

    private fun isEnabled() = SkyHanniMod.feature.misc.lesserOrbHider
    private val hiddenEntities = CollectionUtils.weakReferenceList<ArmorStand>()

    private val LESSER_TEXTURE by SkullTextureHolder.texture("LESSER_ORB")

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<ArmorStand>) {
        val entity = event.entity
        val itemStack = event.newItemStack ?: return

        if (event.isHand && LESSER_TEXTURE != null && itemStack.getSkullTexture() == LESSER_TEXTURE) {
            hiddenEntities.add(entity)
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onCheckRenderEntity(event: CheckRenderEntityEvent<ArmorStand>) {
        if (!isEnabled()) return

        if (event.entity in hiddenEntities) {
            event.cancel()
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onParticle(event: ParticleEvent) {
        if (!isEnabled()) return
        if (event.type != ParticleTypes.DUST) return

        for (armorStand in hiddenEntities) {
            val distance = armorStand.distanceTo(event.location)
            if (distance < 4) {
                event.cancel()
            }
        }
    }
}
