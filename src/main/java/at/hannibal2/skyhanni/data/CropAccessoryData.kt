package at.hannibal2.skyhanni.data

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.AccessoryBagUpdateEvent
import at.hannibal2.skyhanni.events.ProfileJoinEvent
import at.hannibal2.skyhanni.features.garden.CropAccessory
import at.hannibal2.skyhanni.features.garden.GardenApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.InventoryUtils
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.SafeItemStack
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.ThrottledRun
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object CropAccessoryData {

    private var accessoryInBag = CropAccessory.NONE
    private var accessoryInInventory = CropAccessory.NONE
    private val updater = ThrottledRun(5.seconds, ::update)

    @HandleEvent
    fun onProfileJoin(event: ProfileJoinEvent) {
        accessoryInBag = CropAccessory.NONE
        accessoryInInventory = CropAccessory.NONE
        DelayedRun.runOrNextTick(updater::request)
    }

    @HandleEvent
    fun onAccessoryBagUpdate(event: AccessoryBagUpdateEvent) {
        val items = event.inventoryItems.values
        val bestInPage = bestCropAccessory(items)
        if (bestInPage > accessoryInBag) {
            accessoryInBag = bestInPage
            DelayedRun.runOrNextTick(updater::request)
        }
    }

    @HandleEvent
    private fun onOwnInventoryChange() = updater.request()

    private fun update() {
        if (!SkyBlockUtils.inSkyBlock) return

        accessoryInInventory = bestCropAccessory(InventoryUtils.getItemsInOwnInventory())

        val bestAccessory = maxOf(accessoryInInventory, accessoryInBag)
        if (bestAccessory > cropAccessory) {
            cropAccessory = bestAccessory
        }
    }

    private fun bestCropAccessory(items: Collection<SafeItemStack>) =
        items.mapNotNull { item -> CropAccessory.getByName(item.getInternalName()) }
            .maxOrNull() ?: CropAccessory.NONE

    var cropAccessory: CropAccessory
        get() = GardenApi.storage?.savedCropAccessory ?: CropAccessory.NONE
        private set(accessory) {
            GardenApi.storage?.savedCropAccessory = accessory
        }
}
