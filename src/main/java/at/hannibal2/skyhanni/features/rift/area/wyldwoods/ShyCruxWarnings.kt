package at.hannibal2.skyhanni.features.rift.area.wyldwoods

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.ConfigUpdaterMigrator
import at.hannibal2.skyhanni.data.EntityMovementData
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.title.TitleContext
import at.hannibal2.skyhanni.data.title.TitleManager
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.features.rift.RiftApi
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.ConditionalUtils.onToggle
import at.hannibal2.skyhanni.utils.LocationUtils.distanceToPlayer
import net.minecraft.world.entity.LivingEntity
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@SkyHanniModule
object ShyCruxWarnings {

    private val config get() = RiftApi.config.area.wyldWoods
    private val shyNames = setOf("I'm ugly! :(", "Eek!", "Don't look at me!", "Look away!")

    private val shyEntities = mutableSetOf<LivingEntity>()
    private var title: TitleContext? = null

    @HandleEvent
    private fun onConfigLoad() {
        config.shyWarning.onToggle { updateTitle() }
    }

    @HandleEvent
    private fun onEntityNameUpdate(event: EntityCustomNameUpdateEvent<LivingEntity>) {
        val entity = event.entity
        if (entity.name.string in shyNames) {
            shyEntities += entity
            EntityMovementData.addToTrack(entity)
        } else if (!shyEntities.remove(entity)) return
        updateTitle()
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<LivingEntity>) {
        if (shyEntities.remove(event.entity)) updateTitle()
    }

    @HandleEvent(onlyOnIsland = IslandType.THE_RIFT)
    private fun onEntityMove(event: EntityMoveEvent<LivingEntity>) = updateTitle()

    @HandleEvent
    private fun onWorldChange() {
        shyEntities.clear()
        updateTitle()
    }

    private fun updateTitle() {
        val isNear = config.shyWarning.get() && shyEntities.any { it.distanceToPlayer() < 8 }
        if (isNear) {
            title = title ?: TitleManager.sendTitle("§eLook away!", duration = 10.minutes)
        } else {
            title?.duration = Duration.ZERO
            title?.stop()
            title = null
        }
    }

    @HandleEvent
    fun onConfigFix(event: ConfigUpdaterMigrator.ConfigFixEvent) {
        event.move(9, "rift.area.wyldWoodsConfig", "rift.area.wyldWoods")
    }
}
