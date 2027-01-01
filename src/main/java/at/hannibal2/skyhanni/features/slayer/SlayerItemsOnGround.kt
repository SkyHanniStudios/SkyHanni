package at.hannibal2.skyhanni.features.slayer

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.events.DataWatcherUpdatedEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniRenderWorldEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.ItemUtils.getInternalName
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import at.hannibal2.skyhanni.utils.NeuInternalName
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.collection.TimeLimitedSet
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.drawString
import at.hannibal2.skyhanni.utils.render.WorldRenderUtils.exactLocation
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.SpawnEggItem
import kotlin.time.Duration.Companion.seconds

@SkyHanniModule
object SlayerItemsOnGround {

    private val config get() = SlayerApi.config.itemsOnGround

    private val itemsOnGround = mutableMapOf<ItemEntity, Pair<String, Double>>()
    private val recentlyNearby = TimeLimitedSet<ItemEntity>(2.seconds, useWeakKeys = true)

    @HandleEvent
    private fun onDataWatcherUpdate(event: DataWatcherUpdatedEvent<ItemEntity>) {
        val itemStack = event.entity.item
        if (itemStack.getItem() is SpawnEggItem) return
        val internalName = itemStack.getInternalName().takeIf { it != NeuInternalName.NONE } ?: return
        itemsOnGround[event.entity] = SlayerApi.getItemNameAndPrice(internalName, itemStack.count)
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ItemEntity>) {
        DelayedRun.runDelayed(2.seconds) { itemsOnGround -= event.entity }
    }

    @HandleEvent
    private fun onWorldChange() = itemsOnGround.clear()

    @HandleEvent
    fun onRenderWorld(event: SkyHanniRenderWorldEvent) {
        if (!isEnabled()) return

        for ([item, nameAndPrice] in itemsOnGround) {
            val [name, price] = nameAndPrice
            if (config.minimumPrice <= price && item.distanceToPlayer() < 15) recentlyNearby.add(item)
            if (item !in recentlyNearby) continue
            val location = event.exactLocation(item).up(0.8)
            event.drawString(location, name)
        }
    }

    fun isEnabled() = SkyBlockUtils.inSkyBlock && config.enabled &&
        SlayerApi.isInCorrectArea && SlayerApi.hasActiveQuest()
}
