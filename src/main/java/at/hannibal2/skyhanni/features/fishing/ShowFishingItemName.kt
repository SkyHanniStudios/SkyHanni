package at.hannibal2.skyhanni.features.fishing

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.events.DataWatcherUpdatedEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.features.fishing.FishingApi.isBait
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ItemUtils.cleanName
import at.hannibal2.skyhanni.utils.ItemUtils.getSkullTexture
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.SkullTextureHolder
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.compat.InventoryCompat.orNull
import at.hannibal2.skyhanni.utils.compat.formattedTextCompatLeadingWhiteLessResets
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.exactLocation
import net.minecraft.world.entity.item.ItemEntity
import kotlin.time.Duration.Companion.milliseconds

@SkyHanniModule
object ShowFishingItemName {

    private val config get() = SkyHanniMod.feature.fishing.fishedItemName
    private val itemsOnGround = mutableMapOf<ItemEntity, GroundItem>()

    // Textures taken from Skytils - moved to REPO
    private val CHEAP_COINS_1 by SkullTextureHolder.texture("COINS_1")
    private val CHEAP_COINS_2 by SkullTextureHolder.texture("COINS_2")
    private val cheapCoins get() = setOfNotNull(CHEAP_COINS_1, CHEAP_COINS_2)

    private data class GroundItem(val text: String, val isBait: Boolean)

    @HandleEvent
    private fun onDataWatcherUpdate(event: DataWatcherUpdatedEvent<ItemEntity>) {
        val itemStack = event.entity.item.orNull() ?: return
        val isBait = itemStack.count == 1 && itemStack.isBait()

        val text = if (itemStack.getSkullTexture() in cheapCoins) "§6Coins" else buildString {
            append(if (isBait) "§c§l- §r" else "§a§l+ §r")
            if (itemStack.count != 1) append("§7x${itemStack.count} §r")
            append(if (isBait) "§7${itemStack.cleanName}" else itemStack.hoverName.formattedTextCompatLeadingWhiteLessResets())
        }
        itemsOnGround[event.entity] = GroundItem(text, isBait)
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ItemEntity>) {
        DelayedRun.runDelayed(750.milliseconds) { itemsOnGround.remove(event.entity) }
    }

    @HandleEvent
    private fun onWorldChange() = itemsOnGround.clear()

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        for ([item, groundItem] in itemsOnGround) {
            val [text, isBait] = groundItem
            if (isBait && !config.showBaits) continue
            if (item.distanceToPlayer() > 15) continue
            val location = event.exactLocation(item).up(0.8)
            event.drawString(location, text)
        }
    }

    private fun inCorrectArea(): Boolean {
        if (IslandType.HUB.isInIsland()) {
            SkyBlockUtils.graphArea?.let {
                if (it.endsWith(" Atrium") || it.endsWith(" Museum")) return false
                if (it == "Fashion Shop" || it == "Shen's Auction") return false
            }
        }
        return !(IslandType.THE_END.isInIsland())
    }

    fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled && FishingApi.holdingRod && inCorrectArea()
}
