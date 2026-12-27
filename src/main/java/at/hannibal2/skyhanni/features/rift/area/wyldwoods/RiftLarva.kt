package at.hannibal2.skyhanni.features.rift.area.wyldwoods

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.api.event.PollingHandler
import at.hannibal2.skyhanni.events.ConfigLoadEvent
import at.hannibal2.skyhanni.events.SecondPassedEvent
import at.hannibal2.skyhanni.events.entity.update.EntityEquipmentUpdateEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ColorUtils.toColor
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.EntityUtils.getEntities
import at.hannibal2.skyhanni.utils.EntityUtils.wearingSkullTexture
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.NeuInternalName.Companion.toInternalName
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object RiftLarva {

    private val config get() = RiftApi.config.area.wyldWoods.larvas
    private var hasHookInHand = false

    private val LARVA_SKULL_TEXTURE by SkullTextureHolder.texture("RIFT_LARVA")

    private val LARVA_HOOK = "LARVA_HOOK".toInternalName()

    @OptIn(PollingHandler::class)
    @HandleEvent
    private fun onSecondPassed(event: SecondPassedEvent) {
        if (!isEnabled()) return

        checkHand()
    }

    private fun checkHand() {
        hasHookInHand = InventoryUtils.getItemInHand()?.getInternalName() == LARVA_HOOK
    }

    @HandleEvent
    private fun onEntityEquipmentUpdate(event: EntityEquipmentUpdateEvent<ArmorStand>) {
        if (isEnabled()) tryAdd(event.entity)
    }

    private fun tryAdd(stand: ArmorStand) {
        if (!stand.wearingSkullTexture(LARVA_SKULL_TEXTURE)) return
        val color = config.highlightColor.toColor().addAlpha(1)
        RenderLivingEntityHelper.setEntityColor(stand, color) { isEnabled() && hasHookInHand }
    }

    // This only gets called on config change, so the performance impact is minimal
    @OptIn(AllEntitiesGetter::class)
    @HandleEvent
    fun onConfigLoad(event: ConfigLoadEvent) {
        config.highlight.onToggle {
            getEntities<ArmorStand>().forEach(::tryAdd)
        }
    }

    private fun isEnabled() = RiftApi.inRift() && config.highlight.get()
}
