package at.hannibal2.skyhanni.features.garden.visitor

import at.hannibal2.skyhanni.api.event.HandleEvent
import at.hannibal2.skyhanni.config.features.garden.visitor.VisitorConfig.VisitorBlockBehaviour
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenJson
import at.hannibal2.skyhanni.data.jsonobjects.repo.GardenVisitor
import at.hannibal2.skyhanni.events.RepositoryReloadEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityClickEvent
import at.hannibal2.skyhanni.events.entity.generic.EntityEnterWorldEvent
import at.hannibal2.skyhanni.mixins.hooks.RenderLivingEntityHelper
import at.hannibal2.skyhanni.skyhannimodule.SkyHanniModule
import at.hannibal2.skyhanni.utils.AllEntitiesGetter
import at.hannibal2.skyhanni.utils.ChatUtils
import at.hannibal2.skyhanni.utils.ColorUtils.addAlpha
import at.hannibal2.skyhanni.utils.ConditionalUtils.onEnable
import at.hannibal2.skyhanni.utils.DelayedRun
import at.hannibal2.skyhanni.utils.EntityUtils
import at.hannibal2.skyhanni.utils.EntityUtils.getEntitiesNearby
import at.hannibal2.skyhanni.utils.EntityUtils.getSkinTexture
import at.hannibal2.skyhanni.utils.LorenzColor
import at.hannibal2.skyhanni.utils.LorenzVec
import at.hannibal2.skyhanni.utils.PlayerUtils
import at.hannibal2.skyhanni.utils.SkyBlockUtils
import at.hannibal2.skyhanni.utils.getLorenzVec
import at.hannibal2.skyhanni.utils.toLorenzVec
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player

@SkyHanniModule
object HighlightVisitorsOutsideOfGarden {

    private var visitorJson = emptyMap<String?, List<GardenVisitor>>()

    private val config get() = VisitorApi.config

    @HandleEvent
    fun onRepoReload(event: RepositoryReloadEvent) {
        visitorJson = event.getConstant<GardenJson>(
            "Garden",
        ).visitors.values.groupBy {
            it.mode
        }
        for (list in visitorJson.values) {
            for (visitor in list) {
                visitor.skinOrType = visitor.skinOrType?.replace("\\n", "")?.replace("\n", "")
            }
        }
        DelayedRun.runOrNextTick(::highlightAll)
    }

    private fun getSkinOrTypeFor(entity: Entity): String {
        if (entity is Player) {
            return entity.getSkinTexture() ?: "no skin"
        }
        return entity.javaClass.simpleName
    }

    private fun isVisitor(entity: Entity): Boolean {
        val island = SkyBlockUtils.currentIsland.islandData?.apiName ?: return false
        val possibleJsons = visitorJson[island] ?: return false
        val skinOrType = getSkinOrTypeFor(entity)
        return possibleJsons.any {
            (it.position == null || it.position.distance(entity.blockPosition().toLorenzVec()) < 1) &&
                it.skinOrType == skinOrType
        }
    }

    @HandleEvent
    private fun onConfigLoad() {
        config.highlightVisitors.onEnable { highlightAll() }
    }

    @HandleEvent
    private fun onIslandJoin() = highlightAll()

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityEnterWorld(event: EntityEnterWorldEvent<LivingEntity>) = highlight(event.entity)

    @OptIn(AllEntitiesGetter::class)
    private fun highlightAll() = EntityUtils.getEntities<LivingEntity>().forEach(::highlight)

    private fun highlight(entity: LivingEntity) {
        if (!config.highlightVisitors.get() || entity is ArmorStand || !isVisitor(entity)) return
        val color = LorenzColor.DARK_RED.toColor().addAlpha(50)
        RenderLivingEntityHelper.setEntityColor(entity, color, isPinned = true) { config.highlightVisitors.get() }
    }

    private val shouldBlock
        get() = when (config.blockInteracting) {
            VisitorBlockBehaviour.DONT -> false
            VisitorBlockBehaviour.ALWAYS -> true
            VisitorBlockBehaviour.ONLY_ON_BINGO -> SkyBlockUtils.isBingoProfile
        }

    private fun isVisitorNearby(location: LorenzVec) =
        location.getEntitiesNearby<LivingEntity>(2.0).any { isVisitor(it) }

    @HandleEvent(onlyOnSkyblock = true)
    private fun onEntityClick(event: EntityClickEvent) {
        if (!shouldBlock) return
        if (PlayerUtils.isSneaking()) return
        val entity = event.entity
        if (isVisitor(entity) || (entity is ArmorStand && isVisitorNearby(entity.getLorenzVec()))) {
            ChatUtils.chatAndOpenConfig(
                "Blocked you from interacting with a visitor. Sneak to bypass or click here to change settings.",
                VisitorApi.config::blockInteracting,
            )
            event.cancel()
        }
    }
}
