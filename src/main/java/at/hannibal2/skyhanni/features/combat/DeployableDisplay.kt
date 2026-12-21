package at.hannibal2.skyhanni.features.combat

import at.hannibal2.skyhanni.SkyHanniMod
import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.data.entity.EntityGroup
import at.hannibal2.skyhanni.data.entity.EntityGroupDetection
import at.hannibal2.skyhanni.data.entity.EntityGroupKind
import at.hannibal2.skyhanni.events.entity.EntityGroupEvent
import at.hannibal2.skyhanni.events.entity.update.EntityCustomNameUpdateEvent
import at.hannibal2.skyhanni.events.minecraft.SkyHanniTickEvent
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.EntityUtils.cleanName
import at.hannibal2.skyhanni.utils.NumberUtil.formatInt
import at.hannibal2.skyhanni.utils.RegexUtils.matchMatcher
import at.hannibal2.skyhanni.utils.RenderUtils.renderRenderables
import at.hannibal2.skyhanni.utils.SimpleTimeMark
import at.hannibal2.skyhanni.utils.TimeUtils.format
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.renderables.Renderable
import at.hannibal2.skyhanni.utils.renderables.primitives.text
import net.minecraft.world.entity.decoration.ArmorStand
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@SkyHanniModule
object DeployableDisplay {

    private val config get() = SkyHanniMod.feature.combat.deployable

    private val display = mutableListOf<Renderable>()

    init {
        Deployable.entries.forEach { it.pattern }
    }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityGroupSpawn(event: EntityGroupEvent.Spawn) = useTexturedStand(event.group)

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityGroupUpdate(event: EntityGroupEvent.Update) = useTexturedStand(event.group)

    private fun useTexturedStand(group: EntityGroup) {
        val nameStand = group.takeIf { it.kind == EntityGroupKind.DEPLOYABLE }?.getNameStand() ?: return
        Deployable.entries.firstOrNull { it.entity?.id == nameStand.id }?.entity = group.lead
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
                deployable.entity = EntityGroupDetection.groupOf(entity)?.lead ?: entity
                deployable.expiryTime = time
                for (entry in knownDeployables) {
                    val entryEntity = entry.entity ?: continue
                    if (entryEntity.getLorenzVec().equalsIgnoreY(entity.getLorenzVec())) return@matchMatcher
                }
                knownDeployables.add(deployable)
            }
        }
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onGuiRenderOverlay() {
        if (!config.enabled) return
        if (display.isEmpty()) return
        config.position.renderRenderables(display, 0, "Deployable Overlay")
    }

    @HandleEvent(onlyOnSkyblock = true)
    fun onTick(event: SkyHanniTickEvent) {
        if (!config.enabled) return
        if (!event.isMod(10)) return
        buildDisplay()
    }

    @HandleEvent
    fun onWorldChange() {
        knownDeployables.clear()
        Deployable.entries.forEach { it.reset() }
    }

    private fun buildDisplay() {
        knownDeployables.removeIf { !it.isActive() }
        Deployable.entries.forEach { if (!it.isActive()) it.reset() }
        display.clear()
        for (deployable in knownDeployables) {
            if (deployable.type !in config.displayTypes) continue
            if (config.highestTierOnly && knownDeployables.any { it.type == deployable.type && it.tier > deployable.tier }) continue
            display.add(Renderable.text("$deployable §e${deployable.expiryTime.timeUntil().format()}"))
        }
    }

    fun getActiveDeployables(): List<Deployable> {
        return knownDeployables.filter { it.isActive() }
    }
}
