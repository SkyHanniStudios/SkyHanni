package at.hannibal2.skyhanni.features.combat

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityLeaveWorldEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityMoveEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils.cleanName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.collection.CollectionUtils.takeIfNotEmpty
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@SkyHanniModule
object DeployableDisplay {

    private val config get() = SkyHanniMod.feature.combat.deployable

    private var activeDeployables = emptyList<Deployable>()

    init {
        Deployable.entries.forEach { it.pattern }
    }

    // todo should this be a set?
    private val knownDeployables = mutableListOf<Deployable>()

    @HandleEvent(onlyOnSkyblock = true)
    fun onEntitySpawn(event: EntityCustomNameUpdateEvent<ArmorStand>) {
        // TODO: Have some way to not list all the features that need this
        if (!config.enabled && !config.deployableReminder.enabled) return
        val entity = event.entity
        for (deployable in Deployable.entries) {
            deployable.pattern.matchMatcher(entity.cleanName) {
                if (!deployable.isInRange(entity)) return@matchMatcher
                val time = SimpleTimeMark.now() + group("time").formatInt().toDuration(DurationUnit.SECONDS)
                if (deployable.expiryTime > time && deployable.isActive()) return@matchMatcher
                deployable.entity = entity
                deployable.expiryTime = time
                knownDeployables.removeIf { !it.isActive() }
                val location = entity.getLorenzVec()
                if (knownDeployables.none { it.entity?.getLorenzVec()?.equalsIgnoreY(location) == true }) {
                    knownDeployables.add(deployable)
                }
                updateActive()
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityMove(event: EntityMoveEvent<LocalPlayer>) = updateActive()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityLeaveWorld(event: EntityLeaveWorldEvent<ArmorStand>) {
        if (knownDeployables.any { it.entity == event.entity }) DelayedRun.runNextTick(::updateActive)
    }

    private fun updateActive() {
        activeDeployables = getActiveDeployables()
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderOverlay() {
        if (!config.enabled) return
        val display = buildDisplay().takeIfNotEmpty() ?: return
        config.position.renderRenderables(display, 0, "Deployable Overlay")
    }

    @HandleEvent
    fun onWorldChange() {
        knownDeployables.clear()
        activeDeployables = emptyList()
        Deployable.entries.forEach { it.reset() }
    }

    private fun buildDisplay(): List<Renderable> = buildList {
        val active = activeDeployables.filter { it.expiryTime.isInFuture() }
        for (deployable in active) {
            if (deployable.type !in config.displayTypes) continue
            if (config.highestTierOnly && active.any { it.type == deployable.type && it.tier > deployable.tier }) continue
            add(Renderable.text("$deployable §e${deployable.expiryTime.timeUntil().format()}"))
        }
    }

    fun getActiveDeployables(): List<Deployable> {
        return knownDeployables.filter { it.isActive() }
    }
}
