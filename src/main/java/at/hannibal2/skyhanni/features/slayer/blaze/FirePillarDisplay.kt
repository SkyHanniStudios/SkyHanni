package at.hannibal2.skyhanni.features.slayer.blaze

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.IslandType
import at.hannibal2.skyhanni.data.slayer.SlayerApi
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.RegexTest
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.RegexUtils.matchGroup
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderable
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import at.hannibal2.skyhanni.utils.repopatterns.RepoPattern
import net.minecraft.world.entity.decoration.ArmorStand

@SkyHanniModule
object FirePillarDisplay {

    private val config get() = SlayerApi.config.blazes

    @RegexTest("§6§l2s §c§l8 hits")
    private val entityNamePattern by RepoPattern.pattern(
        "slayer.blaze.firepillar.entityname",
        "§6§l(?<seconds>.*)s §c§l8 hits",
    )

    private var display: Renderable? = null
    private var entityId: Int = 0

    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    fun onEntityCustomNameUpdate(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        if (!config.firePillarDisplay) return
        val seconds = entityNamePattern.matchGroup(event.newNameFormatted ?: return, "seconds") ?: return
        entityId = event.entity.id
        display = Renderable.text("§cFire Pillar: §b${seconds}s")
    }

    @HandleEvent
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ArmorStand>) {
        if (event.entity.id == entityId) display = null
    }

    @HandleEvent(onlyOnIsland = IslandType.CRIMSON_ISLE)
    fun onGuiRenderOverlay() {
        if (!config.firePillarDisplay) return

        val display = display ?: return
        config.firePillarDisplayPosition.renderRenderable(display, posLabel = "Fire Pillar")
    }
}
